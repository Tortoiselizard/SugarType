package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Vista flotante ligera que dibuja la flechita del mouse para la capa Trackpad (SUG-100).
 * La punta de la flecha coincide con el origen (0, 0) de la vista para corresponder al píxel
 * con las coordenadas de pantalla. Se monta con FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE.
 */
public class MousePointerOverlayView extends View {

    private static final float WIDTH_DP = 26f;
    private static final float HEIGHT_DP = 30f;
    private static final float STROKE_WIDTH_DP = 1.8f;
    private static final float SHADOW_OFFSET_Y_DP = 1.5f;

    private final float density;
    private final int pointerWidthPx;
    private final int pointerHeightPx;
    private final Path pointerPath = new Path();
    private final Path shadowPath = new Path();
    private final Paint shadowPaint;
    private final Paint fillPaint;
    private final Paint strokePaint;

    public MousePointerOverlayView(Context context) {
        super(context);
        this.density = Math.max(0.5f, context.getResources().getDisplayMetrics().density);
        this.pointerWidthPx = Math.max(1, Math.round(WIDTH_DP * density));
        this.pointerHeightPx = Math.max(1, Math.round(HEIGHT_DP * density));

        this.shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.shadowPaint.setStyle(Paint.Style.FILL);
        this.shadowPaint.setColor(0x66000000);

        this.fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.fillPaint.setStyle(Paint.Style.FILL);
        this.fillPaint.setColor(Color.WHITE);

        this.strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.strokePaint.setStyle(Paint.Style.STROKE);
        this.strokePaint.setColor(0xFF1C1B1F);
        this.strokePaint.setStrokeWidth(STROKE_WIDTH_DP * density);
        this.strokePaint.setStrokeJoin(Paint.Join.ROUND);
        this.strokePaint.setStrokeCap(Paint.Cap.ROUND);

        buildPaths();

        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private void buildPaths() {
        // Silueta fiel al mockup aprobado (Mockups/sug-100-vista-flotante-capa-trackpad-y-puntero.html),
        // alineada con la punta en el origen superior izquierdo.
        float inset = (STROKE_WIDTH_DP * 0.5f) * density;
        pointerPath.reset();
        pointerPath.moveTo(inset, inset);
        pointerPath.lineTo(inset, 23.0f * density + inset);
        pointerPath.lineTo(6.5f * density + inset, 17.2f * density + inset);
        pointerPath.lineTo(11.2f * density + inset, 26.0f * density + inset);
        pointerPath.lineTo(14.8f * density + inset, 24.2f * density + inset);
        pointerPath.lineTo(10.2f * density + inset, 15.5f * density + inset);
        pointerPath.lineTo(19.5f * density + inset, 15.5f * density + inset);
        pointerPath.close();

        shadowPath.reset();
        shadowPath.set(pointerPath);
        shadowPath.offset(0f, SHADOW_OFFSET_Y_DP * density);
    }

    public int getPointerWidthPx() {
        return pointerWidthPx;
    }

    public int getPointerHeightPx() {
        return pointerHeightPx;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(pointerWidthPx, pointerHeightPx);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawPath(shadowPath, shadowPaint);
        canvas.drawPath(pointerPath, fillPaint);
        canvas.drawPath(pointerPath, strokePaint);
    }
}
