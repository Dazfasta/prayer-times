package io.github.dazfasta.prayertimes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.HapticFeedbackConstants;
import android.view.Surface;
import android.view.View;

/** The direction to the Kaaba. The sensor is on only while this is on the screen. Without a compass in the phone it shows the angle with north up. */
final class Compass extends View implements SensorEventListener {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path arrow = new Path();
    private final int text, accent; private final float qibla, turn, dp; private final SensorManager sensors; final Sensor sensor;
    private final float[] m = new float[9], m2 = new float[9], o = new float[3];
    private float heading; private boolean first = true, right;

    Compass(Context c, double lat, double lon) {
        super(c); text = c.getColor(R.color.text); accent = c.getColor(R.color.accent); dp = c.getResources().getDisplayMetrics().density;
        qibla = (float) Times.qibla(lat, lon); turn = new GeomagneticField((float) lat, (float) lon, 0, System.currentTimeMillis()).getDeclination();     // the compass points at magnetic north
        sensors = c.getSystemService(SensorManager.class); sensor = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
    }
    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (sensor == null) return;
        sensors.unregisterListener(this);
        if (v == VISIBLE) sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI);
    }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); if (sensor != null) sensors.unregisterListener(this); }
    @Override public void onAccuracyChanged(Sensor s, int a) { }

    @Override public void onSensorChanged(SensorEvent e) {
        SensorManager.getRotationMatrixFromVector(m, e.values);
        int r = getDisplay() == null ? 0 : getDisplay().getRotation(), x = SensorManager.AXIS_X, y = SensorManager.AXIS_Y;     // a phone on its side, or unfolded
        if (r == Surface.ROTATION_90) { x = SensorManager.AXIS_Y; y = SensorManager.AXIS_MINUS_X; }
        if (r == Surface.ROTATION_180) { x = SensorManager.AXIS_MINUS_X; y = SensorManager.AXIS_MINUS_Y; }
        if (r == Surface.ROTATION_270) { x = SensorManager.AXIS_MINUS_Y; y = SensorManager.AXIS_X; }
        SensorManager.remapCoordinateSystem(m, x, y, m2); SensorManager.getOrientation(m2, o);
        float now = (float) Math.toDegrees(o[0]) + turn, d = near(now - heading);
        if (first) { heading = now; first = false; } else if (Math.abs(d) < 0.15f) return; else heading += d * 0.25f;         // soft, without shaking
        boolean ok = Math.abs(near(qibla - heading)) < (right ? 5 : 3);
        if (ok && !right) performHapticFeedback(android.os.Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS);
        right = ok; invalidate();
    }
    private static float near(float a) { a %= 360; return a > 180 ? a - 360 : a < -180 ? a + 360 : a; }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) - 14 * dp;
        p.setStyle(Paint.Style.FILL); p.setColor(right ? accent : text); p.setAlpha(right ? 255 : 150);       // the mark at the top: where the phone points
        arrow.rewind(); arrow.moveTo(x, y - r + 1 * dp); arrow.lineTo(x - 7 * dp, y - r - 11 * dp); arrow.lineTo(x + 7 * dp, y - r - 11 * dp); arrow.close(); c.drawPath(arrow, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth((right ? 4 : 2) * dp); p.setAlpha(right ? 255 : 60); c.drawCircle(x, y, r, p);
        c.save(); c.rotate(-heading, x, y); p.setColor(text); p.setStrokeWidth(2 * dp); p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 24; i++) { p.setAlpha(i % 6 == 0 ? 170 : 50); if (i > 0) c.drawLine(x, y - r + 9 * dp, x, y - r + (i % 6 == 0 ? 19 : 14) * dp, p); c.rotate(15, x, y); }
        p.setStyle(Paint.Style.FILL); p.setAlpha(200); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextSize(17 * dp); c.drawText("N", x, y - r + 24 * dp, p);
        c.restore(); c.save(); c.rotate(qibla - heading, x, y);
        p.setColor(accent); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5 * dp); c.drawLine(x, y, x, y - r + 74 * dp, p); p.setStyle(Paint.Style.FILL); c.drawCircle(x, y, 7 * dp, p);
        arrow.rewind(); arrow.moveTo(x, y - r + 56 * dp); arrow.lineTo(x - 13 * dp, y - r + 78 * dp); arrow.lineTo(x + 13 * dp, y - r + 78 * dp); arrow.close(); c.drawPath(arrow, p);
        float k = y - r + 38 * dp, h = 12 * dp; p.setColor(0xFF1A1A1A); c.drawRoundRect(x - h, k - h, x + h, k + h, 3 * dp, 3 * dp, p); p.setColor(0xFFE0B64C); c.drawRect(x - h, k - 6 * dp, x + h, k - 2.5f * dp, p);       // the Kaaba
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f * dp); p.setAlpha(150); c.drawRoundRect(x - h, k - h, x + h, k + h, 3 * dp, 3 * dp, p);
        c.restore();
    }
}
