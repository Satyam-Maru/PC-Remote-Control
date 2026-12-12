package com.moj.remotecontrol.bluetooth.hid

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HidKeyMapperTest {

    @Test
    fun charToKeyStroke_mapsLowercaseAndUppercaseLetters() {
        val lowerA = HidKeyMapper.charToKeyStroke('a')
        val lowerZ = HidKeyMapper.charToKeyStroke('z')
        val upperA = HidKeyMapper.charToKeyStroke('A')
        val upperZ = HidKeyMapper.charToKeyStroke('Z')

        assertThat(lowerA).isEqualTo(HidKeyStroke(HidKeyCode.A, HidKeyCode.MOD_NONE))
        assertThat(lowerZ).isEqualTo(HidKeyStroke(HidKeyCode.Z, HidKeyCode.MOD_NONE))
        assertThat(upperA).isEqualTo(HidKeyStroke(HidKeyCode.A, HidKeyCode.MOD_LEFT_SHIFT))
        assertThat(upperZ).isEqualTo(HidKeyStroke(HidKeyCode.Z, HidKeyCode.MOD_LEFT_SHIFT))
    }

    @Test
    fun charToKeyStroke_mapsDigitsAndCommonPunctuation() {
        assertThat(HidKeyMapper.charToKeyStroke('1')).isEqualTo(HidKeyStroke(HidKeyCode.NUM_1))
        assertThat(HidKeyMapper.charToKeyStroke('0')).isEqualTo(HidKeyStroke(HidKeyCode.NUM_0))
        assertThat(HidKeyMapper.charToKeyStroke('!')).isEqualTo(
            HidKeyStroke(HidKeyCode.NUM_1, HidKeyCode.MOD_LEFT_SHIFT)
        )
        assertThat(HidKeyMapper.charToKeyStroke('@')).isEqualTo(
            HidKeyStroke(HidKeyCode.NUM_2, HidKeyCode.MOD_LEFT_SHIFT)
        )
        assertThat(HidKeyMapper.charToKeyStroke('/')).isEqualTo(HidKeyStroke(HidKeyCode.SLASH))
        assertThat(HidKeyMapper.charToKeyStroke('?')).isEqualTo(
            HidKeyStroke(HidKeyCode.SLASH, HidKeyCode.MOD_LEFT_SHIFT)
        )
        assertThat(HidKeyMapper.charToKeyStroke('\n')).isEqualTo(HidKeyStroke(HidKeyCode.ENTER))
        assertThat(HidKeyMapper.charToKeyStroke('\t')).isEqualTo(HidKeyStroke(HidKeyCode.TAB))
    }

    @Test
    fun textToKeyStrokes_mapsMixedStringAndSkipsUnsupportedChars() {
        val strokes = HidKeyMapper.textToKeyStrokes("Hi!😀\n")

        assertThat(strokes).containsExactly(
            HidKeyStroke(HidKeyCode.H, HidKeyCode.MOD_LEFT_SHIFT),
            HidKeyStroke(HidKeyCode.I, HidKeyCode.MOD_NONE),
            HidKeyStroke(HidKeyCode.NUM_1, HidKeyCode.MOD_LEFT_SHIFT),
            HidKeyStroke(HidKeyCode.ENTER, HidKeyCode.MOD_NONE)
        ).inOrder()
    }
}
