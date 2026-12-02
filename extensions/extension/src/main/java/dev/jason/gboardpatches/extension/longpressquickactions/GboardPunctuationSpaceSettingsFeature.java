package dev.jason.gboardpatches.extension.longpressquickactions;

import android.content.Context;

import java.util.Collections;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.settings.GboardNewSettingsHighlight;
import dev.jason.gboardpatches.extension.settings.GboardPatchesIcons;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/** Top-level Keyboard Tools entry for stripping unwanted spaces before punctuation marks. */
public final class GboardPunctuationSpaceSettingsFeature
        implements GboardPatchesSettingsContract.Feature {

    private final Context context;

    public GboardPunctuationSpaceSettingsFeature(Context context) {
        this.context = context;
    }

    @Override
    public String getEntryTitle() {
        return text(context, R.string.gboard_patches_strip_space_before_punct_title);
    }

    @Override
    public String getEntrySummary() {
        return text(context, R.string.gboard_patches_strip_space_before_punct_summary);
    }

    @Override
    public int getEntryIcon() {
        return GboardPatchesIcons.BOLT;
    }

    @Override
    public String getEntryTone() {
        return "blue";
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        Context ctx = host.getContext();
        GboardNewSettingsHighlight.markItemViewed(
                ctx, GboardNewSettingsHighlight.ITEM_STRIP_SPACE_BEFORE_PUNCT);
        boolean enabled = GboardLongPressQuickActionsSettings
                .isStripSpaceBeforePunctuationEnabled(ctx);
        GboardPatchesSettingsContract.ToggleRow toggle = new GboardPatchesSettingsContract.ToggleRow(
                text(ctx, R.string.gboard_patches_strip_space_before_punct_title),
                text(ctx, R.string.gboard_patches_strip_space_before_punct_summary),
                true,
                enabled,
                value -> GboardLongPressQuickActionsSettings
                        .writeStripSpaceBeforePunctuation(ctx, value));
        return new GboardPatchesSettingsContract.Screen(
                text(ctx, R.string.gboard_patches_strip_space_before_punct_title),
                text(ctx, R.string.gboard_patches_header_badge),
                text(ctx, R.string.gboard_patches_strip_space_before_punct_title),
                text(ctx, R.string.gboard_patches_strip_space_before_punct_summary),
                Collections.emptyList(),
                Collections.singletonList(new GboardPatchesSettingsContract.Section(
                        text(ctx, R.string.gboard_patches_strip_space_before_punct_title),
                        Collections.singletonList(toggle))));
    }

    private static String text(Context context, int resId) {
        return GboardSettingsText.get(context, resId);
    }
}
