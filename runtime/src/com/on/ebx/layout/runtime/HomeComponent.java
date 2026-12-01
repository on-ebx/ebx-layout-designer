package com.on.ebx.layout.runtime;

import java.util.Locale;

import com.fasterxml.jackson.databind.JsonNode;
import com.orchestranetworks.service.Session;

/**
 * A block another module adds to the home pages of the Layout Designer (1.32.0). The module registers it once, under a name
 * of its own ({@code <module>.<block>}), with {@link HomeComponents#register}, and removes it when it stops; the page builder
 * then lists it under "Other modules", and a page that holds it calls {@link #render} for each reader.
 * <p>
 * Contract:
 * <ul>
 * <li>{@link #render} runs in the reader's session: read only what that session may see, and escape every value written into
 * the HTML. The HTML is inserted as it is; a {@code <script>} in it does not run. A link opening an EBX page needs
 * {@code target="_top"}.</li>
 * <li>An exception thrown by {@link #render} is shown to page editors only (its message); other readers see nothing.</li>
 * <li>The answer is kept per reader for {@link #cacheSeconds()} seconds (0: computed at each display).</li>
 * <li>A block's settings are the keys of its JSON object other than {@code type}, {@code frame}, {@code title}, {@code tone},
 * {@code roles}, {@code id}: never name a setting after one of them.</li>
 * </ul>
 * The registry lives in the shared runtime jar, so the module's classes stay its own: the Layout Designer calls the component
 * through this interface only.
 */
public interface HomeComponent
{
	/** The name shown in the builder's palette. */
	String getLabel(Locale pLocale);

	/** One sentence under the name in the palette, or null. */
	default String getDescription(final Locale pLocale)
	{
		return null;
	}

	/** The HTML of the block for this reader. */
	String render(Session pSession, JsonNode pBlock, Locale pLocale);

	/**
	 * The block's settings in the builder, as JSON: {@code {"def": {<starting values>}, "spec": [<controls>]}}, a control being
	 * {@code {"k": "text"|"num"|"chk"|"sel"|"seg"|"src"|"field"|"fields"|"roles", "p": "<setting>", "l": "<label>", ...}}
	 * (the controls of the built-in blocks; {@code l} may be {@code ["<French>", "<English>"]}). Null: no setting.
	 */
	default String designerSpec()
	{
		return null;
	}

	/** How long an answer is kept for a reader, in seconds. */
	default int cacheSeconds()
	{
		return 60;
	}
}
