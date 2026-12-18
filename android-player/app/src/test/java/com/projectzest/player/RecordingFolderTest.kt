package com.projectzest.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingFolderTest {
    @Test fun recordingFoldersAreDetected() {
        assertTrue(isRecordingFolder("/storage/emulated/0/Recordings/Voice Recorder"))
        assertTrue(isRecordingFolder("/storage/emulated/0/rec"))
        assertTrue(isRecordingFolder("/storage/emulated/0/Recordings"))
        assertTrue(isRecordingFolder("/storage/emulated/0/Call recordings"))
        assertTrue(isRecordingFolder("/storage/emulated/0/Sound_Recorder"))
    }

    @Test fun musicFoldersAreKept() {
        assertFalse(isRecordingFolder("/storage/emulated/0/Music"))
        assertFalse(isRecordingFolder("/storage/emulated/0/Download"))
        assertFalse(isRecordingFolder("/storage/emulated/0/Music/The Voice"))
        assertFalse(isRecordingFolder("/storage/emulated/0/Music/Recreation"))
    }
}
