package com.kichi.spatial;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local Kichi workspace. No native JavaScript interface is exposed to embedded sites. */
public final class SpatialActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String ORIGIN = "https://" + HOST;
    private static final String PAGE = ORIGIN + "/index.html";
    private static final String XR_URL = "https://kichikrish792-sys.github.io/kichi-os/?v=40b2551";
    private static final int CAMERA = 101, PICK_MEDIA = 102, SAVE_NOTE = 103;
    private WebView web;
    private FrameLayout root;
    private PermissionRequest pendingCamera;
    private ValueCallback<Uri[]> fileCallback;
    private String pendingNote;
    private View fullscreen;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    @Override protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(19, 28, 39));
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        setContentView(root);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.setBackgroundColor(Color.rgb(19, 28, 39));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setGeolocationEnabled(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WorkspaceClient());
        web.setWebChromeClient(new WorkspaceChrome());
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }
        web.loadUrl(PAGE);
    }

    private boolean local(Uri url) {
        return "https".equals(url.getScheme()) && HOST.equals(url.getEncodedAuthority());
    }

    private boolean inWorkspace() {
        return web != null && PAGE.equals(web.getUrl()) && !isFinishing() && !isDestroyed();
    }

    private void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private final class WorkspaceClient extends WebViewClient {
        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            Uri url = req.getUrl();
            if (req.isForMainFrame() && PAGE.equals(url.toString()) && "GET".equals(req.getMethod())) {
                try {
                    return new WebResourceResponse("text/html", "UTF-8", getAssets().open("index.html"));
                } catch (IOException e) {
                    return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(
                            "Workspace unavailable. Press Back to open the launcher.".getBytes(StandardCharsets.UTF_8)));
                }
            }
            // Remote resources and sandboxed HTTPS frames may load, never a replacement shell.
            if (local(url) || req.isForMainFrame()) {
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                        Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
            return null;
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (!request.isForMainFrame()) return !("https".equals(url.getScheme()) && !local(url));
            return navigate(url);
        }

        @SuppressWarnings("deprecation")
        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return navigate(Uri.parse(url));
        }

        private boolean navigate(Uri url) {
            if (PAGE.equals(url.toString())) return false;
            if (!inWorkspace() || !local(url)) return true;
            switch (url.getPath() == null ? "" : url.getPath()) {
                case "/phone-apps":
                    finish();
                    break;
                case "/webxr":
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(XR_URL))
                                .addCategory(Intent.CATEGORY_BROWSABLE));
                    } catch (ActivityNotFoundException e) {
                        message("No WebXR browser found. Use Camera + hands.");
                    }
                    break;
                case "/export-note":
                    saveNote();
                    break;
                default:
                    break;
            }
            return true;
        }
    }

    private final class WorkspaceChrome extends WebChromeClient {
        @Override public void onPermissionRequest(PermissionRequest request) {
            String[] resources = request.getResources();
            if (!inWorkspace() || !local(request.getOrigin()) || pendingCamera != null
                    || resources.length != 1 || !PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resources[0])) {
                request.deny();
                return;
            }
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
            } else {
                pendingCamera = request;
                requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA);
            }
        }

        @Override public void onPermissionRequestCanceled(PermissionRequest request) {
            if (pendingCamera == request) pendingCamera = null;
        }

        @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                                   FileChooserParams params) {
            if (!inWorkspace() || fileCallback != null) return false;
            List<String> types = new ArrayList<>();
            for (String entry : params.getAcceptTypes()) {
                for (String type : entry.split(",")) {
                    String mime = type.trim();
                    if (mime.equals("image/*") || mime.equals("audio/*") || mime.equals("video/*")) {
                        types.add(mime);
                    }
                }
            }
            if (types.isEmpty()) return false;
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(types.size() == 1 ? types.get(0) : "*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]))
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
            fileCallback = callback;
            try {
                startActivityForResult(pick, PICK_MEDIA);
            } catch (ActivityNotFoundException e) {
                fileCallback = null;
                callback.onReceiveValue(null);
                message("No file picker available.");
            }
            return true;
        }

        @Override public void onShowCustomView(View view, CustomViewCallback callback) {
            if (fullscreen != null) {
                callback.onCustomViewHidden();
                return;
            }
            fullscreen = view;
            fullscreenCallback = callback;
            root.addView(view, new FrameLayout.LayoutParams(-1, -1));
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }

        @Override public void onHideCustomView() {
            closeFullscreen();
        }
    }

    private void closeFullscreen() {
        if (fullscreen == null) return;
        root.removeView(fullscreen);
        fullscreen = null;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        WebChromeClient.CustomViewCallback callback = fullscreenCallback;
        fullscreenCallback = null;
        callback.onCustomViewHidden();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code != CAMERA || pendingCamera == null) return;
        PermissionRequest request = pendingCamera;
        pendingCamera = null;
        if (inWorkspace() && grants.length == 1 && grants[0] == PackageManager.PERMISSION_GRANTED) {
            request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
        } else {
            request.deny();
        }
    }

    private void saveNote() {
        if (pendingNote != null) return;
        web.evaluateJavascript("document.querySelector('#left .panel[data-id=notes] textarea').value", json -> {
            if (!inWorkspace() || json == null || "null".equals(json)) return;
            try {
                pendingNote = new JSONArray("[" + json + "]").getString(0);
                Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "Kichi-OS-Notes.txt");
                startActivityForResult(create, SAVE_NOTE);
            } catch (JSONException | ActivityNotFoundException e) {
                pendingNote = null;
                message("Could not open a save location.");
            }
        });
    }

    private void addSelected(List<Uri> selected, Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme())) return;
        try {
            String type = getContentResolver().getType(uri);
            if (type != null && (type.startsWith("image/") || type.startsWith("video/")
                    || type.startsWith("audio/"))) selected.add(uri);
        } catch (SecurityException ignored) {
            // Only return documents that the system picker made accessible.
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        boolean ok = result == RESULT_OK && data != null;
        if (code == PICK_MEDIA && fileCallback != null) {
            ValueCallback<Uri[]> callback = fileCallback;
            fileCallback = null;
            List<Uri> selected = new ArrayList<>();
            if (ok) {
                ClipData clip = data.getClipData();
                if (clip == null) addSelected(selected, data.getData());
                else for (int i = 0; i < clip.getItemCount(); i++) addSelected(selected, clip.getItemAt(i).getUri());
            }
            callback.onReceiveValue(selected.isEmpty() ? null : selected.toArray(new Uri[0]));
        } else if (code == SAVE_NOTE && pendingNote != null) {
            String text = pendingNote;
            pendingNote = null;
            if (ok && data.getData() != null && "content".equals(data.getData().getScheme())) {
                Uri uri = data.getData();
                new Thread(() -> {
                    try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new IOException();
                        out.write(text.getBytes(StandardCharsets.UTF_8));
                    } catch (IOException | SecurityException e) {
                        runOnUiThread(() -> message("Could not save note."));
                    }
                }).start();
            }
        }
    }

    private void back() {
        if (fullscreen != null) {
            closeFullscreen();
        } else if (inWorkspace()) {
            web.evaluateJavascript("window.kichiBack && window.kichiBack()", handled -> {
                if (!"true".equals(handled)) finish();
            });
        } else finish();
    }

    @Override public void onBackPressed() { back(); }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override protected void onStop() {
        if (inWorkspace() && fileCallback == null && pendingNote == null) {
            web.evaluateJavascript("window.kichiPause && window.kichiPause()", null);
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (pendingCamera != null) pendingCamera.deny();
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        if (web != null) {
            closeFullscreen();
            ((ViewGroup)web.getParent()).removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
