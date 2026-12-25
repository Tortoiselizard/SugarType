package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EvdevTouchParserTest {

    private static final String REAL_GETEVENT_LP_OUTPUT =
            "add device 1: /dev/input/event5\n"
                    + "  name:     \"awinic_haptic\"\n"
                    + "  events:\n"
                    + "    FF  (0015): FF_RUMBLE\n"
                    + "  input props:\n"
                    + "    <none>\n"
                    + "add device 2: /dev/input/event4\n"
                    + "  name:     \"goodix_ts\"\n"
                    + "  events:\n"
                    + "    KEY (0001): KEY_POWER BTN_TOOL_FINGER BTN_TOUCH\n"
                    + "    ABS (0003): ABS_X                 : value 0, min 0, max 17280, fuzz 0, flat 0, resolution 0\n"
                    + "                ABS_Y                 : value 0, min 0, max 38272, fuzz 0, flat 0, resolution 0\n"
                    + "                ABS_MT_SLOT           : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0\n"
                    + "                ABS_MT_TOUCH_MAJOR    : value 0, min 0, max 255, fuzz 0, flat 0, resolution 0\n"
                    + "                ABS_MT_POSITION_X     : value 0, min 0, max 17280, fuzz 0, flat 0, resolution 0\n"
                    + "                ABS_MT_POSITION_Y     : value 0, min 0, max 38272, fuzz 0, flat 0, resolution 0\n"
                    + "                ABS_MT_TRACKING_ID    : value 0, min 0, max 65535, fuzz 0, flat 0, resolution 0\n"
                    + "  input props:\n"
                    + "    INPUT_PROP_DIRECT\n"
                    + "add device 3: /dev/input/event2\n"
                    + "  name:     \"uinput-xiaomi\"\n"
                    + "  events:\n"
                    + "    KEY (0001): KEY_POWER KEY_MENU KEY_BACK\n"
                    + "  input props:\n"
                    + "    <none>\n";

    private static EvdevTouchParser.TouchDeviceInfo defaultDevice() {
        return new EvdevTouchParser.TouchDeviceInfo(
                "/dev/input/event4",
                "goodix_ts",
                0,
                17280,
                0,
                38272,
                9,
                true
        );
    }

    private static final class RecordingListener implements EvdevTouchParser.Listener {
        final List<Float> positionsX = new ArrayList<>();
        final List<Float> positions = new ArrayList<>();
        final List<Float> fingerUpsX = new ArrayList<>();
        final List<Float> fingerUps = new ArrayList<>();

        @Override
        public void onLivePosition(float screenX, float screenY) {
            positionsX.add(screenX);
            positions.add(screenY);
        }

        @Override
        public void onFingerUp(float lastScreenX, float lastScreenY) {
            fingerUpsX.add(lastScreenX);
            fingerUps.add(lastScreenY);
        }
    }

    private static void appendPacket(
            ByteArrayOutputStream out,
            boolean is64Bit,
            int type,
            int code,
            int value
    ) {
        if (is64Bit) {
            for (int i = 0; i < 16; i++) {
                out.write(0);
            }
        } else {
            for (int i = 0; i < 8; i++) {
                out.write(0);
            }
        }
        out.write(type & 0xFF);
        out.write((type >> 8) & 0xFF);
        out.write(code & 0xFF);
        out.write((code >> 8) & 0xFF);
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 24) & 0xFF);
    }

    @Test
    public void isValidDevicePathAcceptsOnlyStrictEvdevPaths() {
        assertTrue(EvdevTouchParser.isValidDevicePath("/dev/input/event0"));
        assertTrue(EvdevTouchParser.isValidDevicePath("/dev/input/event4"));
        assertTrue(EvdevTouchParser.isValidDevicePath("/dev/input/event123"));

        assertFalse(EvdevTouchParser.isValidDevicePath(null));
        assertFalse(EvdevTouchParser.isValidDevicePath(""));
        assertFalse(EvdevTouchParser.isValidDevicePath("/dev/input/event"));
        assertFalse(EvdevTouchParser.isValidDevicePath("/dev/input/event1234"));
        assertFalse(EvdevTouchParser.isValidDevicePath("/dev/input/event4; id"));
        assertFalse(EvdevTouchParser.isValidDevicePath("/dev/input/event4\n"));
        assertFalse(EvdevTouchParser.isValidDevicePath("/tmp/event4"));
        assertFalse(EvdevTouchParser.isValidDevicePath("../dev/input/event4"));
    }

    @Test
    public void parseGeteventLpFindsTouchscreenAndRejectsInvalidOutputs() {
        EvdevTouchParser.TouchDeviceInfo info =
                EvdevTouchParser.parseGeteventLp(REAL_GETEVENT_LP_OUTPUT);
        assertNotNull(info);
        assertEquals("/dev/input/event4", info.devicePath);
        assertEquals("goodix_ts", info.name);
        assertEquals(0, info.minX);
        assertEquals(17280, info.maxX);
        assertEquals(0, info.minY);
        assertEquals(38272, info.maxY);
        assertEquals(9, info.maxSlot);
        assertTrue(info.hasInputPropDirect);

        assertNull(EvdevTouchParser.parseGeteventLp(null));
        assertNull(EvdevTouchParser.parseGeteventLp(""));
        assertNull(EvdevTouchParser.parseGeteventLp(
                "add device 1: /dev/input/event1;rm\n  name: \"goodix_ts\"\n"
        ));
    }

    @Test
    public void decodes64BitPacketsWithChunkedReadsAndTrackingIdUp() {
        RecordingListener listener = new RecordingListener();
        EvdevTouchParser parser = new EvdevTouchParser(
                defaultDevice(),
                540f,
                2350f,
                1080,
                2392,
                EvdevTouchParser.ROTATION_0,
                true,
                listener
        );

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        // Movimiento vertical a mitad de pantalla (rawY = 19136 -> ~1195.5 px)
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 19136);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        // Segundo movimiento hacia arriba (rawY = 15308 -> ~956.4 px)
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 15308);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        // Levantamiento del dedo (ABS_MT_TRACKING_ID = -1)
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_TRACKING_ID, -1);
        appendPacket(stream, true, EvdevTouchParser.EV_KEY, EvdevTouchParser.BTN_TOUCH, 0);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        // Paquetes posteriores al levantamiento deben ignorarse
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 1000);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);

        byte[] all = stream.toByteArray();
        // Alimentar en trozos impares para validar el búfer parcial entre lecturas
        int[] chunks = {11, 17, 29, 24, 15, all.length};
        int pos = 0;
        for (int size : chunks) {
            if (pos >= all.length) {
                break;
            }
            int len = Math.min(size, all.length - pos);
            byte[] slice = new byte[len];
            System.arraycopy(all, pos, slice, 0, len);
            parser.feedBytes(slice, len);
            pos += len;
        }

        assertTrue(parser.isFinished());
        assertEquals(2, listener.positions.size());
        assertEquals(1195.5f, listener.positions.get(0), 1.0f);
        assertEquals(956.4f, listener.positions.get(1), 1.0f);
        assertEquals(1, listener.fingerUps.size());
        assertEquals(956.4f, listener.fingerUps.get(0), 1.0f);
    }

    @Test
    public void decodes32BitPacketsAndHandlesBtnTouchUpWithoutTrackingId() {
        RecordingListener listener = new RecordingListener();
        EvdevTouchParser parser = new EvdevTouchParser(
                defaultDevice(),
                540f,
                2350f,
                1080,
                2392,
                EvdevTouchParser.ROTATION_0,
                false,
                listener
        );

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        appendPacket(stream, false, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 22400);
        appendPacket(stream, false, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        appendPacket(stream, false, EvdevTouchParser.EV_KEY, EvdevTouchParser.BTN_TOUCH, 0);
        appendPacket(stream, false, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);

        byte[] bytes = stream.toByteArray();
        parser.feedBytes(bytes, bytes.length);

        assertTrue(parser.isFinished());
        assertEquals(1, listener.positions.size());
        assertEquals(1399.4f, listener.positions.get(0), 1.0f);
        assertEquals(1, listener.fingerUps.size());
        assertEquals(1399.4f, listener.fingerUps.get(0), 1.0f);
    }

    @Test
    public void matchesClosestMultiTouchSlotAndIgnoresOtherSlots() {
        RecordingListener listener = new RecordingListener();
        // El usuario tocó en (540, 2360). Slot 0 tiene otro dedo arriba (900, 900); slot 1 es el nuestro.
        EvdevTouchParser parser = new EvdevTouchParser(
                defaultDevice(),
                540f,
                2360f,
                1080,
                2392,
                EvdevTouchParser.ROTATION_0,
                true,
                listener
        );

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        // Batch 1: ambos slots reportan coordenadas
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_SLOT, 0);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_X, 14400);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 14400);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_SLOT, 1);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_X, 8640);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 37200);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);

        // Batch 2: slot 0 se mueve y se levanta -> NO debe terminar ni mover nuestra sesión
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_SLOT, 0);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 4000);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_TRACKING_ID, -1);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);

        // Batch 3: slot 1 sube a y = 24000 (~1499 px) y luego se levanta
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_SLOT, 1);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_Y, 24000);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_TRACKING_ID, -1);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);

        byte[] bytes = stream.toByteArray();
        parser.feedBytes(bytes, bytes.length);

        assertEquals(1, parser.getMatchedSlot());
        assertTrue(parser.isFinished());
        assertEquals(2, listener.positions.size());
        assertEquals(2324.0f, listener.positions.get(0), 2.0f);
        assertEquals(1499.4f, listener.positions.get(1), 2.0f);
        assertEquals(1, listener.fingerUps.size());
        assertEquals(1499.4f, listener.fingerUps.get(0), 2.0f);
    }

    @Test
    public void mapsLandscapeRotationsAccurately() {
        // En ROTATION_90, mover el dedo hacia arriba en pantalla corresponde a reducir sensor X.
        RecordingListener listener = new RecordingListener();
        EvdevTouchParser parser = new EvdevTouchParser(
                defaultDevice(),
                1200f,
                1050f,
                2392,
                1080,
                EvdevTouchParser.ROTATION_90,
                true,
                listener
        );

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        // nx = 0.5 -> screenY = (1 - 0.5) * 1079 = 539.5
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_X, 8640);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        byte[] bytes = stream.toByteArray();
        parser.feedBytes(bytes, bytes.length);

        assertEquals(1, listener.positions.size());
        assertEquals(539.5f, listener.positions.get(0), 1.0f);

        float[] rot270 = EvdevTouchParser.mapNormalizedToScreen(
                0.25f, 0.5f, 2392, 1080, EvdevTouchParser.ROTATION_270
        );
        assertEquals(2391f * 0.5f, rot270[0], 0.5f);
        assertEquals(1079f * 0.25f, rot270[1], 0.5f);
    }

    @Test
    public void emitsNaNOnFingerUpWhenNoPositionWasReceivedInStream() {
        RecordingListener listener = new RecordingListener();
        EvdevTouchParser parser = new EvdevTouchParser(
                defaultDevice(),
                540f,
                2350f,
                1080,
                2392,
                EvdevTouchParser.ROTATION_0,
                true,
                listener
        );

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_TRACKING_ID, -1);
        appendPacket(stream, true, EvdevTouchParser.EV_KEY, EvdevTouchParser.BTN_TOUCH, 0);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);

        byte[] bytes = stream.toByteArray();
        parser.feedBytes(bytes, bytes.length);

        assertTrue(parser.isFinished());
        assertTrue(listener.positions.isEmpty());
        assertEquals(1, listener.fingerUps.size());
        assertTrue(Float.isNaN(listener.fingerUps.get(0)));

        // También sin ABS_MT_TRACKING_ID (solo BTN_TOUCH = 0)
        RecordingListener listenerBtn = new RecordingListener();
        EvdevTouchParser parserBtn = new EvdevTouchParser(
                defaultDevice(),
                540f,
                2350f,
                1080,
                2392,
                EvdevTouchParser.ROTATION_0,
                true,
                listenerBtn
        );
        ByteArrayOutputStream streamBtn = new ByteArrayOutputStream();
        appendPacket(streamBtn, true, EvdevTouchParser.EV_KEY, EvdevTouchParser.BTN_TOUCH, 0);
        appendPacket(streamBtn, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        byte[] bytesBtn = streamBtn.toByteArray();
        parserBtn.feedBytes(bytesBtn, bytesBtn.length);

        assertTrue(parserBtn.isFinished());
        assertTrue(listenerBtn.positions.isEmpty());
        assertEquals(1, listenerBtn.fingerUps.size());
        assertTrue(Float.isNaN(listenerBtn.fingerUps.get(0)));
        assertTrue(Float.isNaN(listenerBtn.fingerUpsX.get(0)));
    }

    @Test
    public void tracksHorizontalScreenXForLateralEdgeGestures() {
        RecordingListener listener = new RecordingListener();
        EvdevTouchParser parser = new EvdevTouchParser(
                defaultDevice(),
                10f,
                1500f,
                1080,
                2392,
                EvdevTouchParser.ROTATION_0,
                true,
                listener
        );

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        // Movimiento puramente horizontal hacia adentro: rawX = 4320 -> ~270 px, rawX = 8640 -> ~540 px
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_X, 4320);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_POSITION_X, 8640);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);
        appendPacket(stream, true, EvdevTouchParser.EV_ABS, EvdevTouchParser.ABS_MT_TRACKING_ID, -1);
        appendPacket(stream, true, EvdevTouchParser.EV_SYN, EvdevTouchParser.SYN_REPORT, 0);

        byte[] bytes = stream.toByteArray();
        parser.feedBytes(bytes, bytes.length);

        assertTrue(parser.isFinished());
        assertEquals(2, listener.positionsX.size());
        assertEquals(269.75f, listener.positionsX.get(0), 1.0f);
        assertEquals(539.5f, listener.positionsX.get(1), 1.0f);
        assertEquals(539.5f, parser.getLastEmittedX(), 1.0f);
        assertEquals(1, listener.fingerUpsX.size());
        assertEquals(539.5f, listener.fingerUpsX.get(0), 1.0f);
    }
}
