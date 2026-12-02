package com.pocket.ui.text;

import android.content.Context;
import android.graphics.Typeface;
import androidx.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

public class Fonts {

	public static final String GRAPHIK_CSS = "graphik-lcg_mobile.css";

	public enum Font {
		GRAPHIK_LCG_BOLD(10, "graphik_lcg_bold_no_leading.otf"),
		GRAPHIK_LCG_MEDIUM(1, "graphik_lcg_medium_no_leading.otf"),
		GRAPHIK_LCG_MEDIUM_ITALIC(2, "graphik_lcg_medium_italic_no_leading.otf"),
		GRAPHIK_LCG_REGULAR(3, "graphik_lcg_regular_no_leading.otf"),
		GRAPHIK_LCG_REGULAR_ITALIC(4, "graphik_lcg_regular_italic_no_leading.otf"),

		BLANCO_REGULAR(5, "blanco_osf_regular.otf"),
		BLANCO_BOLD(6, "blanco_osf_bold.otf"),
		BLANCO_ITALIC(7, "blanco_osf_italic.otf"),
		BLANCO_BOLD_ITALIC(8, "blanco_osf_bold_italic.otf"),

		DOYLE_MEDIUM(9, "doyle_medium.otf"),

		ICONS(10, "pocket_icons.ttf");

		private final int attrValue;
		final String filename;

		Font(int attrValue, String filename) {
			this.attrValue = attrValue;
			this.filename = filename;
		}
	}

	private static final Map<Font, Typeface> cache = new HashMap<>();

	public static @Nullable Typeface get(Context context, int attrValue) {
		for (Font font : Font.values()) {
			if (font.attrValue == attrValue) {
				return get(context, font);
			}
		}
		return null;
	}

	public static Typeface get(Context context, Font font) {
		Typeface typeFace = cache.get(font);
		if (typeFace == null) {
			try {
				typeFace = Typeface.createFromAsset(context.getAssets(), font.filename);
			} catch (Throwable ignored) {
				typeFace = fallbackTypeface(font);
			}
			cache.put(font, typeFace);
		}
		return typeFace;
	}

	private static Typeface fallbackTypeface(Font font) {
		switch (font) {
			case GRAPHIK_LCG_BOLD:
			case GRAPHIK_LCG_MEDIUM:
			case DOYLE_MEDIUM:
				return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
			case GRAPHIK_LCG_MEDIUM_ITALIC:
				return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC);
			case GRAPHIK_LCG_REGULAR_ITALIC:
				return Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC);
			case BLANCO_REGULAR:
				return Typeface.SERIF;
			case BLANCO_BOLD:
				return Typeface.create(Typeface.SERIF, Typeface.BOLD);
			case BLANCO_ITALIC:
				return Typeface.create(Typeface.SERIF, Typeface.ITALIC);
			case BLANCO_BOLD_ITALIC:
				return Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC);
			default:
				return Typeface.SANS_SERIF;
		}
	}
}
