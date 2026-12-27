package dev.gcy.roamconnect;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.hardware.display.DisplayManager;
import android.view.TextureView;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

@SuppressWarnings("deprecation")
public final class ScanActivity extends Activity implements TextureView.SurfaceTextureListener {
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private TextureView preview;
    private final QrFrame sequence = new QrFrame();
    private TextView hint;
    private Camera camera;
    private static final int PICK_PHOTO = 2;
    private boolean active, readingPhoto;
    private int width, height, rotation, lastRotation;
    private boolean tablet;
    private final DisplayManager.DisplayListener rotationListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) {
            if (camera != null && lastRotation != getWindowManager().getDefaultDisplay().getRotation()) {
                stop();
                start();
            }
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        preview = new TextureView(this);
        preview.setSurfaceTextureListener(this);
        root.addView(preview);
        int pad = Math.round(32 * getResources().getDisplayMetrics().density);
        preview.setOnClickListener(v -> focus());
        hint = new TextView(this);
        hint.setText(sequence.progress());
        hint.setTextColor(0xffffffff);
        hint.setBackgroundColor(0xbb081426);
        hint.setGravity(Gravity.CENTER);
        hint.setTextSize(17);
        hint.setPadding(pad, pad * 2, pad, pad);
        root.addView(hint, MATCH_PARENT, WRAP_CONTENT);
        Button cancel = new Button(this);
        cancel.setText("返回首页");
        cancel.setTextColor(0xff53e4c0);
        cancel.setBackgroundColor(0xdd081426);
        cancel.setPadding(pad, pad, pad, 2 * pad);
        cancel.setOnClickListener(v -> finish());
        Button album = new Button(this);
        album.setText("从相册选择");
        album.setTextColor(0xff081426);
        album.setBackgroundColor(0xff53e4c0);
        album.setPadding(pad / 2, pad, pad / 2, 2 * pad);
        album.setOnClickListener(v -> choosePhoto());
        LinearLayout actions = new LinearLayout(this);
        actions.addView(cancel, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        actions.addView(album, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        root.addView(actions, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM));
        tablet = "dev.wangye.piremote.pad".equals(getPackageName());
        if (tablet) {
            root.removeAllViews();
            actions.removeAllViews();
            setContentView(new ScanPanel(cancel, album));
        } else setContentView(root);
        if (!permitted() && state == null) requestPermissions(new String[] { Manifest.permission.CAMERA }, 1);
    }

    /** A square crop matches QrFrame.decode. Never place controls over the QR image. */
    private final class ScanPanel extends FrameLayout {
        final LinearLayout tools;
        private final float density;
        private int dp(int n) { return Math.round(n*density); }

        ScanPanel(Button cancel, Button album) {
            super(ScanActivity.this);
            density = getResources().getDisplayMetrics().density;
            setBackgroundColor(0xff081426);
            addView(preview,new LayoutParams(1,1,Gravity.CENTER));
            tools = new LinearLayout(getContext());
            tools.setGravity(Gravity.CENTER);
            tools.setOrientation(LinearLayout.VERTICAL);
            tools.setPadding(dp(16),dp(8),dp(16),dp(8));
            hint.setPadding(0,dp(6),0,dp(14));
            hint.setTextSize(16);
            tools.addView(hint,MATCH_PARENT,WRAP_CONTENT);
            for (Button b : new Button[]{album,cancel}) {
                b.setPadding(dp(10),dp(8),dp(10),dp(8));
                b.setMinHeight(dp(48));
                android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
                shape.setColor(b == album ? 0xff53e4c0 : 0xff163249);
                shape.setCornerRadius(dp(14));
                b.setBackground(shape);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
                lp.topMargin=dp(8);
                tools.addView(b,lp);
            }
            android.widget.ScrollView scroll = new android.widget.ScrollView(getContext());
            scroll.setFillViewport(true);
            scroll.addView(tools,MATCH_PARENT,WRAP_CONTENT);
            addView(scroll,new LayoutParams(MATCH_PARENT,WRAP_CONTENT));
            if (Build.VERSION.SDK_INT >= 35) setOnApplyWindowInsetsListener((v,insets) -> {
                android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                setPadding(edges.left,edges.top,edges.right,edges.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        @Override protected void onMeasure(int ws, int hs) {
            int w = Math.max(1,MeasureSpec.getSize(ws)-getPaddingLeft()-getPaddingRight());
            int h = Math.max(1,MeasureSpec.getSize(hs)-getPaddingTop()-getPaddingBottom());
            boolean side = PadLayout.scanSide(Math.round(w/density),Math.round(h/density));
            LayoutParams controls = (LayoutParams)getChildAt(1).getLayoutParams();
            controls.width = side ? Math.min(dp(340),w/3) : Math.min(w,dp(500));
            controls.height = side ? h : Math.min(h/2,dp(218));
            controls.gravity = side ? Gravity.RIGHT | Gravity.CENTER_VERTICAL : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            LayoutParams image = (LayoutParams)preview.getLayoutParams();
            image.rightMargin = side ? controls.width : 0;
            image.bottomMargin = side ? 0 : controls.height;
            image.gravity = Gravity.LEFT | Gravity.TOP;
            int areaW = w-image.rightMargin, areaH = h-image.bottomMargin;
            int size = Math.max(1,Math.min(areaW,areaH)-dp(24));
            image.width = image.height = size;
            image.leftMargin=(areaW-size)/2;
            image.topMargin=(areaH-size)/2;
            super.onMeasure(ws,hs);
        }
    }

    private void choosePhoto() {
        if (readingPhoto) return;
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        if (Build.VERSION.SDK_INT >= 33) {
            Intent photos = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
            if (photos.resolveActivity(getPackageManager()) != null) pick = photos;
        }
        stop();
        try { startActivityForResult(pick, PICK_PHOTO); }
        catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            hint.setText("未找到可用的相册，请用相机扫码");
            start();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_PHOTO || result != RESULT_OK || data == null || data.getData() == null) return;
        readingPhoto = true;
        hint.setText("正在识别图片…");
        decoder.execute(() -> {
            String code = decodePhoto(data.getData());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                readingPhoto = false;
                if (code != null && (PiLink.quick(code) != null || PiLink.parse(code) != null)) {
                    complete(code);
                    return;
                }
                hint.setText(code != null && code.startsWith("pi-remote:part:")
                        ? "这是动态码的一帧，请改选静态码图片或直接扫码"
                        : "未识别到 Pi 连接码，请选择包含完整二维码的图片");
                start();
            });
        });
    }

    private String decodePhoto(Uri uri) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(input, null, options);
            }
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 3072) options.inSampleSize *= 2;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                Bitmap image = BitmapFactory.decodeStream(input, null, options);
                if (image == null) return null;
                int w = image.getWidth(), h = image.getHeight();
                int[] pixels = new int[w * h];
                image.getPixels(pixels, 0, w, 0, 0, w, h);
                image.recycle();
                return QrFrame.photo(pixels, w, h);
            }
        } catch (IOException | SecurityException error) {
            return null;
        }
    }

    private void complete(String code) {
        setResult(RESULT_OK, new Intent().putExtra("scan", code));
        finish();
    }

    private boolean permitted() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] grants) {
        super.onRequestPermissionsResult(code, names, grants);
        if (permitted()) start();
        else showCameraSettings();
    }

    private void showCameraSettings() {
        hint.setText("可从相册选择图片，或点这里开启相机权限");
        hint.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        if (tablet) getSystemService(DisplayManager.class).registerDisplayListener(rotationListener,null);
        if (!readingPhoto && !permitted()) showCameraSettings();
        start();
    }

    private void start() {
        if (!active || readingPhoto || isFinishing() || camera != null || !preview.isAvailable() || !permitted()) return;
        if (hint.hasOnClickListeners()) {
            hint.setOnClickListener(null);
            hint.setText(sequence.progress());
        }
        try {
            Camera.CameraInfo info = new Camera.CameraInfo();
            int id = 0;
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) { id = i; break; }
            }
            Camera.getCameraInfo(id, info);
            camera = Camera.open(id);
            lastRotation = getWindowManager().getDefaultDisplay().getRotation();
            int display = lastRotation * 90;
            rotation = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
                    ? (720 - info.orientation - display) % 360 : (info.orientation - display + 360) % 360;
            Camera.Parameters params = camera.getParameters();
            Camera.Size best = params.getPreviewSize();
            for (Camera.Size s : params.getSupportedPreviewSizes()) {
                if (Math.abs(s.width - 1920) + Math.abs(s.height - 1080)
                        < Math.abs(best.width - 1920) + Math.abs(best.height - 1080)) best = s;
            }
            width = best.width;
            height = best.height;
            params.setPreviewSize(width, height);
            params.setPreviewFormat(ImageFormat.NV21);
            if (params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            }
            camera.setParameters(params);
            camera.setDisplayOrientation(rotation);
            fit();
            camera.setPreviewTexture(preview.getSurfaceTexture());
            camera.setErrorCallback((code, source) -> { if (camera == source) unavailable(); });
            camera.startPreview();
            camera.setOneShotPreviewCallback(this::decode);
        } catch (IOException | RuntimeException e) {
            unavailable();
        }
    }

    private void focus() {
        if (camera == null) return;
        try {
            camera.cancelAutoFocus();
            camera.autoFocus((ok, source) -> {
                if (camera == source) preview.postDelayed(() -> {
                    if (camera == source) source.cancelAutoFocus();
                }, 1200);
            });
        } catch (RuntimeException unavailable) {
            hint.setText("请稍微拉远设备，拍清完整二维码");
        }
    }

    private void fit() {
        if (camera == null) return;
        float aspect = rotation % 180 == 0 ? (float) width / height : (float) height / width;
        int w = preview.getWidth(), h = preview.getHeight();
        if (w < 1 || h < 1) return;
        float ratio = aspect * h / w;
        Matrix transform = new Matrix();
        transform.setScale(Math.max(1f, ratio), Math.max(1f, 1f / ratio), w / 2f, h / 2f);
        preview.setTransform(transform);
    }

    private void decode(byte[] frame, Camera source) {
        if (camera != source) return;
        int w = width, h = height;
        decoder.execute(() -> {
            String text = QrFrame.decode(frame, w, h);
            runOnUiThread(() -> {
                if (source != camera) return;
                String code = text == null ? null : sequence.accept(text);
                if (code == null) {
                    if (text != null) hint.setText(sequence.progress());
                    source.setOneShotPreviewCallback(this::decode);
                } else {
                    complete(code);
                }
            });
        });
    }

    private void unavailable() {
        stop();
        new AlertDialog.Builder(this).setTitle("无法打开相机").setMessage("请检查相机是否被占用，或从相册选择二维码。")
                .setNeutralButton("从相册选择", (d, i) -> choosePhoto())
                .setPositiveButton("重试", (d, i) -> start()).setNegativeButton("返回首页", (d, i) -> finish())
                .setOnCancelListener(d -> finish()).show();
    }

    private void stop() {
        if (camera != null) {
            camera.release();
            camera = null;
        }
    }

    @Override protected void onPause() {
        active = false;
        if (tablet) getSystemService(DisplayManager.class).unregisterDisplayListener(rotationListener);
        stop();
        super.onPause();
    }

    @Override protected void onDestroy() {
        decoder.shutdownNow();
        super.onDestroy();
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { start(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { fit(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { stop(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
}
