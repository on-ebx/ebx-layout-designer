package com.on.ebx.layout.designer;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.function.Predicate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.LayoutStore;

/**
 * Announcements of a home page ("maintenance on the 12th from 8 pm"): a list at the root of the page, so that they show
 * at the top of EVERY version of the page, the standard one, each variant and each user's own page alike, between two
 * dates, for everyone or for some roles. A user may mark one as read (it then stays hidden for them), unless the page
 * says it may not be dismissed.
 * <p>
 * Each one: {@code {"id", "level": "info"|"warn"|"alert", "head": {locale: text}, "text": {locale: Markdown}, "from",
 * "until", "roles": [...], "dismiss": true}}. {@code from} and {@code until} are a date ({@code 2026-12-12}) or a date and
 * a time ({@code 2026-12-12T20:00}) in the server's time zone; a date alone as {@code until} means the end of that day;
 * empty means "from now" and "with no end".
 */
final class HomePageAnnouncements
{
	static final String KEY = "announcements";
	static final Set<String> LEVELS = Collections.unmodifiableSet(new LinkedHashSet<String>(Arrays.asList("info", "warn", "alert")));
	static final int MAX = 20;
	static final int MAX_TEXT = 4000;
	static final String ID_PATTERN = "[A-Za-z0-9_.-]{1,40}";

	private HomePageAnnouncements()
	{
	}

	/**
	 * The instant a text names, in milliseconds; null when it is blank. A date alone is its first millisecond, or its
	 * last one when {@code pEnd}. Throws {@link IllegalArgumentException} when the text is not a date.
	 */
	static Long instant(final String pText, final TimeZone pZone, final boolean pEnd)
	{
		if (pText == null || pText.trim().isEmpty())
		{
			return null;
		}
		final String t = pText.trim().replace(' ', 'T');
		final String[] formats = t.length() == 10 ? new String[] { "yyyy-MM-dd" }
			: t.length() == 16 ? new String[] { "yyyy-MM-dd'T'HH:mm" } : new String[] { "yyyy-MM-dd'T'HH:mm:ss" };
		for (final String f : formats)
		{
			try
			{
				final SimpleDateFormat p = new SimpleDateFormat(f);
				p.setLenient(false);
				p.setTimeZone(pZone);
				final long at = p.parse(t).getTime();
				return Long.valueOf(t.length() == 10 && pEnd ? at + 24L * 3600_000L - 1L : at);
			}
			catch (final ParseException ex)
			{
				// next format
			}
		}
		throw new IllegalArgumentException("not a date: " + pText);
	}

	private static Long instantOrNull(final JsonNode pAnn, final String pKey, final TimeZone pZone, final boolean pEnd)
	{
		try
		{
			return HomePageAnnouncements.instant(pAnn.path(pKey).asText(""), pZone, pEnd);
		}
		catch (final IllegalArgumentException ex)
		{
			return null;
		}
	}

	/** "scheduled" (not yet), "active", or "ended", at this instant. */
	static String state(final JsonNode pAnn, final long pNow, final TimeZone pZone)
	{
		final Long from = HomePageAnnouncements.instantOrNull(pAnn, "from", pZone, false);
		final Long until = HomePageAnnouncements.instantOrNull(pAnn, "until", pZone, true);
		if (from != null && pNow < from.longValue())
		{
			return "scheduled";
		}
		if (until != null && pNow > until.longValue())
		{
			return "ended";
		}
		return "active";
	}

	/** What is wrong with the announcements of a page, as "announcements[i]: …" texts; empty when nothing is. */
	static List<String> problems(final JsonNode pList, final TimeZone pZone)
	{
		final List<String> out = new ArrayList<String>();
		if (pList == null || pList.isMissingNode() || pList.isNull())
		{
			return out;
		}
		if (!pList.isArray())
		{
			out.add(HomePageAnnouncements.KEY + ": must be a list");
			return out;
		}
		if (pList.size() > HomePageAnnouncements.MAX)
		{
			out.add(HomePageAnnouncements.KEY + ": at most " + HomePageAnnouncements.MAX + " announcements (" + pList.size() + ")");
		}
		final Set<String> ids = new HashSet<String>();
		for (int i = 0; i < pList.size(); i++)
		{
			final JsonNode a = pList.get(i);
			final String where = HomePageAnnouncements.KEY + "[" + i + "]";
			if (!a.isObject())
			{
				out.add(where + ": must be an object");
				continue;
			}
			final String id = a.path("id").asText("");
			if (!id.matches(HomePageAnnouncements.ID_PATTERN))
			{
				out.add(where + ".id: 1 to 40 letters, digits, - _ . (\"" + id + "\")");
			}
			else if (!ids.add(id))
			{
				out.add(where + ".id: \"" + id + "\" is used twice");
			}
			final String level = a.path("level").asText("info");
			if (!HomePageAnnouncements.LEVELS.contains(level))
			{
				out.add(where + ".level: one of info, warn, alert (\"" + level + "\")");
			}
			if (!HomePageAnnouncements.hasText(a.get("head")) && !HomePageAnnouncements.hasText(a.get("text")))
			{
				out.add(where + ": a title or a text is needed");
			}
			for (final String k : new String[] { "head", "text" })
			{
				final JsonNode v = a.get(k);
				if (v != null && !v.isNull() && !v.isObject() && !v.isTextual())
				{
					out.add(where + "." + k + ": a text, or {locale: text}");
				}
				else if (HomePageAnnouncements.length(v) > HomePageAnnouncements.MAX_TEXT)
				{
					out.add(where + "." + k + ": at most " + HomePageAnnouncements.MAX_TEXT + " characters per locale");
				}
			}
			Long from = null;
			Long until = null;
			try
			{
				from = HomePageAnnouncements.instant(a.path("from").asText(""), pZone, false);
			}
			catch (final IllegalArgumentException ex)
			{
				out.add(where + ".from: a date (2026-12-12) or a date and a time (2026-12-12T20:00) (\"" + a.path("from").asText() + "\")");
			}
			try
			{
				until = HomePageAnnouncements.instant(a.path("until").asText(""), pZone, true);
			}
			catch (final IllegalArgumentException ex)
			{
				out.add(where + ".until: a date (2026-12-12) or a date and a time (2026-12-12T22:00) (\"" + a.path("until").asText() + "\")");
			}
			if (from != null && until != null && until.longValue() < from.longValue())
			{
				out.add(where + ": until is before from");
			}
			final JsonNode roles = a.get("roles");
			if (roles != null && !roles.isNull() && !roles.isArray())
			{
				out.add(where + ".roles: a list of role names");
			}
			final JsonNode dismiss = a.get("dismiss");
			if (dismiss != null && !dismiss.isNull() && !dismiss.isBoolean())
			{
				out.add(where + ".dismiss: true or false");
			}
		}
		return out;
	}

	/** Warnings that do not stop a save: an announcement already ended, one that never ends. */
	static List<String> warnings(final JsonNode pList, final long pNow, final TimeZone pZone)
	{
		final List<String> out = new ArrayList<String>();
		if (pList == null || !pList.isArray())
		{
			return out;
		}
		for (int i = 0; i < pList.size(); i++)
		{
			final JsonNode a = pList.get(i);
			if ("ended".equals(HomePageAnnouncements.state(a, pNow, pZone)))
			{
				out.add(HomePageAnnouncements.KEY + "[" + i + "]: already ended (until " + a.path("until").asText() + "): nobody sees it");
			}
			else if (a.path("until").asText("").trim().isEmpty())
			{
				out.add(HomePageAnnouncements.KEY + "[" + i + "]: no end date: it shows until someone removes it");
			}
		}
		return out;
	}

	private static boolean hasText(final JsonNode pValue)
	{
		if (pValue == null || pValue.isNull())
		{
			return false;
		}
		if (pValue.isTextual())
		{
			return !pValue.asText().trim().isEmpty();
		}
		for (final Iterator<JsonNode> it = pValue.elements(); it.hasNext();)
		{
			if (!it.next().asText("").trim().isEmpty())
			{
				return true;
			}
		}
		return false;
	}

	private static int length(final JsonNode pValue)
	{
		if (pValue == null || pValue.isNull())
		{
			return 0;
		}
		if (pValue.isTextual())
		{
			return pValue.asText().length();
		}
		int max = 0;
		for (final Iterator<JsonNode> it = pValue.elements(); it.hasNext();)
		{
			max = Math.max(max, it.next().asText("").length());
		}
		return max;
	}

	private static boolean forUser(final JsonNode pAnn, final Predicate<String> pHasRole)
	{
		final JsonNode roles = pAnn.path("roles");
		if (!roles.isArray() || roles.size() == 0)
		{
			return true;
		}
		for (final JsonNode r : roles)
		{
			if (pHasRole.test(r.asText()))
			{
				return true;
			}
		}
		return false;
	}

	static boolean dismissible(final JsonNode pAnn)
	{
		return pAnn.path("dismiss").asBoolean(true);
	}

	/**
	 * The announcements this user sees now, in the page's order: active, for one of their roles (or for everyone), not
	 * marked as read by them (unless they may not be dismissed). Only what the page shows is sent: id, level, head, text,
	 * dismiss, until. A malformed entry is left out.
	 */
	static ArrayNode active(final JsonNode pBody, final long pNow, final TimeZone pZone, final Predicate<String> pHasRole, final Set<String> pRead)
	{
		final ArrayNode out = LayoutStore.json().createArrayNode();
		final JsonNode list = pBody == null ? null : pBody.path(HomePageAnnouncements.KEY);
		if (list == null || !list.isArray())
		{
			return out;
		}
		for (final JsonNode a : list)
		{
			if (!a.isObject() || !a.path("id").asText("").matches(HomePageAnnouncements.ID_PATTERN)
				|| !"active".equals(HomePageAnnouncements.state(a, pNow, pZone)) || !HomePageAnnouncements.forUser(a, pHasRole))
			{
				continue;
			}
			final boolean dismiss = HomePageAnnouncements.dismissible(a);
			if (dismiss && pRead != null && pRead.contains(a.path("id").asText()))
			{
				continue;
			}
			final ObjectNode o = out.addObject();
			o.put("id", a.path("id").asText());
			o.put("level", HomePageAnnouncements.LEVELS.contains(a.path("level").asText("info")) ? a.path("level").asText("info") : "info");
			for (final String k : new String[] { "head", "text" })
			{
				if (a.has(k))
				{
					o.set(k, a.get(k).deepCopy());
				}
			}
			o.put("dismiss", dismiss);
			if (!a.path("until").asText("").trim().isEmpty())
			{
				o.put("until", a.path("until").asText().trim());
			}
		}
		return out;
	}

	/** True when this user sees at least one announcement they may mark as read (the page then carries its post button). */
	static boolean anyDismissible(final JsonNode pBody, final long pNow, final TimeZone pZone, final Predicate<String> pHasRole)
	{
		for (final JsonNode a : HomePageAnnouncements.active(pBody, pNow, pZone, pHasRole, null))
		{
			if (a.path("dismiss").asBoolean(false))
			{
				return true;
			}
		}
		return false;
	}

	/** The announcement with this id in the page, or null. */
	static JsonNode find(final JsonNode pBody, final String pId)
	{
		if (pBody == null || pId == null)
		{
			return null;
		}
		for (final JsonNode a : pBody.path(HomePageAnnouncements.KEY))
		{
			if (pId.equals(a.path("id").asText()))
			{
				return a;
			}
		}
		return null;
	}

	/** Adds the announcement to the page, or replaces the one with the same id; true when it replaced one. */
	static boolean upsert(final ObjectNode pBody, final ObjectNode pAnn)
	{
		final JsonNode list = pBody.path(HomePageAnnouncements.KEY);
		final ArrayNode arr = list.isArray() ? (ArrayNode) list : pBody.putArray(HomePageAnnouncements.KEY);
		final String id = pAnn.path("id").asText();
		for (int i = 0; i < arr.size(); i++)
		{
			if (id.equals(arr.get(i).path("id").asText()))
			{
				arr.set(i, pAnn);
				return true;
			}
		}
		arr.add(pAnn);
		return false;
	}

	/** Removes the announcement with this id; true when there was one. */
	static boolean remove(final ObjectNode pBody, final String pId)
	{
		final JsonNode list = pBody.path(HomePageAnnouncements.KEY);
		if (!list.isArray())
		{
			return false;
		}
		final ArrayNode arr = (ArrayNode) list;
		for (int i = 0; i < arr.size(); i++)
		{
			if (pId.equals(arr.get(i).path("id").asText()))
			{
				arr.remove(i);
				if (arr.size() == 0)
				{
					pBody.remove(HomePageAnnouncements.KEY);
				}
				return true;
			}
		}
		return false;
	}

	/** A plain text as {locale: text} for every locale of the instance; an object is kept as it is. */
	static JsonNode localized(final JsonNode pValue, final List<String> pLocales)
	{
		if (pValue == null || pValue.isNull() || !pValue.isTextual())
		{
			return pValue;
		}
		final ObjectNode o = LayoutStore.json().createObjectNode();
		for (final String l : pLocales)
		{
			o.put(l, pValue.asText());
		}
		return o;
	}

	/** The ids of a page's announcements (for a reader whose "read" rows name ids that no longer exist). */
	static Set<String> ids(final JsonNode pBody)
	{
		final Set<String> out = new LinkedHashSet<String>();
		if (pBody != null)
		{
			for (final JsonNode a : pBody.path(HomePageAnnouncements.KEY))
			{
				out.add(a.path("id").asText());
			}
		}
		return out;
	}

	/** For tests: the keys an announcement object may have. */
	static final Set<String> KEYS = Collections.unmodifiableSet(new LinkedHashSet<String>(Arrays.asList("id", "level", "head", "text", "from", "until",
		"roles", "dismiss")));

	static List<String> unknownKeys(final JsonNode pAnn)
	{
		final List<String> out = new ArrayList<String>();
		for (final Iterator<Map.Entry<String, JsonNode>> it = pAnn.fields(); it.hasNext();)
		{
			final String k = it.next().getKey();
			if (!HomePageAnnouncements.KEYS.contains(k))
			{
				out.add(k);
			}
		}
		return out;
	}
}
