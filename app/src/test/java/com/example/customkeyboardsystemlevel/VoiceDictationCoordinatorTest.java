package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.VoiceDictationController.EngineCallback;
import com.example.customkeyboardsystemlevel.VoiceDictationController.ErrorCode;
import com.example.customkeyboardsystemlevel.VoiceDictationController.VoiceRecognitionEngine;
import com.example.customkeyboardsystemlevel.VoiceDictationCoordinator.Notice;
import com.example.customkeyboardsystemlevel.VoiceDictationPolicy.FieldStatus;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VoiceDictationCoordinatorTest {

    private static final class FakeEngine implements VoiceRecognitionEngine {
        boolean available = true;
        int startCount = 0;
        int stopCount = 0;
        int cancelCount = 0;
        int destroyCount = 0;
        EngineCallback lastCallback = null;

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public void startListening(EngineCallback callback) {
            startCount++;
            lastCallback = callback;
        }

        @Override
        public void stopListening() {
            stopCount++;
        }

        @Override
        public void cancel() {
            cancelCount++;
        }

        @Override
        public void destroy() {
            destroyCount++;
        }
    }

    private static final class FakeHost implements VoiceDictationCoordinator.Host {
        FieldStatus fieldStatus = FieldStatus.ALLOWED;
        boolean editingActive = false;
        boolean listeningIndicator = false;
        final List<Boolean> indicatorHistory = new ArrayList<>();
        final List<String> committedTexts = new ArrayList<>();
        final List<Notice> notices = new ArrayList<>();
        int permissionRequests = 0;

        @Override
        public FieldStatus getFieldStatus() {
            return fieldStatus;
        }

        @Override
        public boolean isEditingActive() {
            return editingActive;
        }

        @Override
        public void setListeningIndicator(boolean listening) {
            listeningIndicator = listening;
            indicatorHistory.add(listening);
        }

        @Override
        public void commitDictatedText(String text) {
            committedTexts.add(text);
        }

        @Override
        public void requestRecordAudioPermission() {
            permissionRequests++;
        }

        @Override
        public void notifyUser(Notice notice) {
            notices.add(notice);
        }
    }

    @Test
    public void missingPermissionNotifiesDiscreetlyAndOpensPermissionFlowWithoutCrashing() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> false,
                host
        );

        coordinator.onTriggerDictation();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(0, engine.startCount);
        assertEquals(1, host.permissionRequests);
        assertEquals(Collections.singletonList(Notice.PERMISSION_REQUIRED), host.notices);
        assertTrue(host.committedTexts.isEmpty());
    }

    @Test
    public void unavailableServiceNotifiesUserWithoutTurningOnIndicator() {
        FakeEngine engine = new FakeEngine();
        engine.available = false;
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(0, engine.startCount);
        assertEquals(0, host.permissionRequests);
        assertEquals(Collections.singletonList(Notice.SERVICE_UNAVAILABLE), host.notices);
    }

    @Test
    public void fullFlowHighlightsButtonWritesCommittedTextAndReleasesMicrophone() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();

        assertTrue(coordinator.isListening());
        assertTrue(host.listeningIndicator);
        assertEquals(1, engine.startCount);

        engine.lastCallback.onPartialResult("hola");
        assertTrue(host.committedTexts.isEmpty());
        assertTrue(host.listeningIndicator);

        engine.lastCallback.onFinalResult("hola mundo");

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(1, engine.destroyCount);
        assertEquals(Collections.singletonList("hola mundo"), host.committedTexts);
        assertTrue(host.notices.isEmpty());
        assertEquals(Arrays.asList(true, false, false), host.indicatorHistory);
    }

    @Test
    public void secondTriggerWhileListeningCancelsAndReleasesMicrophoneImmediately() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();
        EngineCallback firstSession = engine.lastCallback;
        assertTrue(coordinator.isListening());
        assertTrue(host.listeningIndicator);

        coordinator.onTriggerDictation();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(1, engine.cancelCount);
        assertEquals(1, engine.destroyCount);

        firstSession.onFinalResult("tardío");
        assertTrue(host.committedTexts.isEmpty());
    }

    @Test
    public void cancelSessionStopsListeningAndReleasesMicrophoneOnHideOrFieldChange() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();
        EngineCallback session = engine.lastCallback;
        assertTrue(coordinator.isListening());

        coordinator.cancelSession();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(1, engine.cancelCount);
        assertEquals(1, engine.destroyCount);

        session.onFinalResult("no debe escribir");
        assertTrue(host.committedTexts.isEmpty());
    }

    @Test
    public void releaseDestroysEngineAndIgnoresFutureTriggers() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();
        EngineCallback session = engine.lastCallback;
        coordinator.release();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(1, engine.cancelCount);
        assertEquals(1, engine.destroyCount);

        session.onFinalResult("descartado");
        coordinator.onTriggerDictation();
        assertEquals(1, engine.startCount);
        assertTrue(host.committedTexts.isEmpty());
    }

    @Test
    public void passwordFieldBlocksDictationOnTriggerWithoutStartingMicrophone() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        host.fieldStatus = FieldStatus.PASSWORD_BLOCKED;
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(0, engine.startCount);
        assertEquals(0, host.permissionRequests);
        assertEquals(Collections.singletonList(Notice.PASSWORD_BLOCKED), host.notices);
    }

    @Test
    public void missingInputConnectionBlocksSilentlyWithoutStartingMicrophoneOrPermissionPrompt() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        host.fieldStatus = FieldStatus.UNAVAILABLE;
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> false,
                host
        );

        coordinator.onTriggerDictation();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(0, engine.startCount);
        assertEquals(0, host.permissionRequests);
        assertTrue(host.notices.isEmpty());
    }

    @Test
    public void focusMovingToPasswordBeforeFinalResultBlocksCommitText() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();
        assertTrue(coordinator.isListening());
        assertTrue(host.listeningIndicator);

        host.fieldStatus = FieldStatus.PASSWORD_BLOCKED;
        engine.lastCallback.onFinalResult("secreto123");

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(1, engine.destroyCount);
        assertTrue(host.committedTexts.isEmpty());
    }

    @Test
    public void lostInputConnectionBeforeFinalResultBlocksCommitText() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();
        host.fieldStatus = FieldStatus.UNAVAILABLE;
        engine.lastCallback.onFinalResult("texto perdido");

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(1, engine.destroyCount);
        assertTrue(host.committedTexts.isEmpty());
    }

    @Test
    public void engineErrorsTurnOffIndicatorAndNotifyOnlyActionableFailures() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();
        engine.lastCallback.onError(ErrorCode.NO_MATCH);
        assertFalse(host.listeningIndicator);
        assertTrue(host.notices.isEmpty());

        coordinator.onTriggerDictation();
        engine.lastCallback.onError(ErrorCode.SPEECH_TIMEOUT);
        assertFalse(host.listeningIndicator);
        assertTrue(host.notices.isEmpty());

        coordinator.onTriggerDictation();
        engine.lastCallback.onError(ErrorCode.AUDIO);
        assertFalse(host.listeningIndicator);
        assertEquals(Collections.singletonList(Notice.DICTATION_FAILED), host.notices);
    }

    @Test
    public void enteringEditingModeCancelsActiveDictationAndReleasesMicrophoneImmediately() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> true,
                host
        );

        coordinator.onTriggerDictation();
        EngineCallback session = engine.lastCallback;
        assertTrue(coordinator.isListening());
        assertTrue(host.listeningIndicator);

        coordinator.onButtonStateChanged(false);
        assertTrue(coordinator.isListening());
        assertEquals(0, engine.cancelCount);

        host.editingActive = true;
        coordinator.onButtonStateChanged(true);

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(1, engine.cancelCount);
        assertEquals(1, engine.destroyCount);

        session.onFinalResult("tardío");
        assertTrue(host.committedTexts.isEmpty());
    }

    @Test
    public void triggerWhileEditingIsBlockedAndKeepsMicrophoneClosed() {
        FakeEngine engine = new FakeEngine();
        FakeHost host = new FakeHost();
        host.editingActive = true;
        VoiceDictationCoordinator coordinator = new VoiceDictationCoordinator(
                engine,
                () -> false,
                host
        );

        coordinator.onTriggerDictation();

        assertFalse(coordinator.isListening());
        assertFalse(host.listeningIndicator);
        assertEquals(0, engine.startCount);
        assertEquals(0, host.permissionRequests);
        assertTrue(host.notices.isEmpty());
    }
}
