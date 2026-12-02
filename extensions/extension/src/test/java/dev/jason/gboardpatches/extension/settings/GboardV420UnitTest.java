package dev.jason.gboardpatches.extension.settings;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

import dev.jason.gboardpatches.extension.keyeffects.GboardKeyEffectsSettings;
import dev.jason.gboardpatches.extension.keyeffects.GboardKeySoundsEngine;
import dev.jason.gboardpatches.extension.longpressquickactions.GboardPunctuationSpaceRuntime;

public final class GboardV420UnitTest {

    @Test
    public void punctuationSpaceStripsOnlyAfterWordAndSingleSpace() {
        Assert.assertTrue(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace("слово "));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace("test "));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace("123 "));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace(") "));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace("слово"));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace("слово  "));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace(". "));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace(", "));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace(" "));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.shouldStripTrailingSpace(""));

        Assert.assertTrue(GboardPunctuationSpaceRuntime.isTargetPunctuation(",", 0));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.isTargetPunctuation(".", 0));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.isTargetPunctuation("!", 0));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.isTargetPunctuation("?", 0));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.isTargetPunctuation(":", 0));
        Assert.assertTrue(GboardPunctuationSpaceRuntime.isTargetPunctuation(";", 0));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.isTargetPunctuation("а", 0));
        Assert.assertFalse(GboardPunctuationSpaceRuntime.isTargetPunctuation(" ", 62));
    }

    @Test
    public void whatsNewResolvesAllMissedReleasesWhenSkippingVersions() {
        List<GboardWhatsNewSheet.ReleaseEntry> from417 =
                GboardWhatsNewSheet.resolveReleasesToDisplay("4.17.1");
        Assert.assertEquals(3, from417.size());
        Assert.assertEquals("4.20.0", from417.get(0).version);
        Assert.assertEquals("4.19.0", from417.get(1).version);
        Assert.assertEquals("4.18.0", from417.get(2).version);

        List<GboardWhatsNewSheet.ReleaseEntry> from418 =
                GboardWhatsNewSheet.resolveReleasesToDisplay("4.18.1");
        Assert.assertEquals(2, from418.size());
        Assert.assertEquals("4.20.0", from418.get(0).version);
        Assert.assertEquals("4.19.0", from418.get(1).version);

        List<GboardWhatsNewSheet.ReleaseEntry> from419 =
                GboardWhatsNewSheet.resolveReleasesToDisplay("4.19.0");
        Assert.assertEquals(1, from419.size());
        Assert.assertEquals("4.20.0", from419.get(0).version);

        List<GboardWhatsNewSheet.ReleaseEntry> fresh =
                GboardWhatsNewSheet.resolveReleasesToDisplay(null);
        Assert.assertEquals(1, fresh.size());
        Assert.assertEquals("4.20.0", fresh.get(0).version);
    }

    @Test
    public void customKeySoundPackAndCustomColorParsingWork() {
        Assert.assertTrue(GboardKeySoundsEngine.isSupportedAudioName("key.ogg"));
        Assert.assertTrue(GboardKeySoundsEngine.isSupportedAudioName("RETRO_BACK.WAV"));
        Assert.assertFalse(GboardKeySoundsEngine.isSupportedAudioName("readme.txt"));
        int[] colors = GboardKeyEffectsSettings.parseCustomColors("#FF0000, #00FF00, #0000FF, #FFFF00");
        Assert.assertEquals(4, colors.length);
    }
}
