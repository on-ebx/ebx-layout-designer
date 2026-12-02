package com.on.ebx.layout.designer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.LayoutStore;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.Request;
import com.onwbp.adaptation.RequestResult;
import com.onwbp.adaptation.RequestSortCriteria;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.permissions.QueryPermissionException;
import com.orchestranetworks.query.Query;
import com.orchestranetworks.query.QueryResult;
import com.orchestranetworks.query.Tuple;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.schema.SchemaTypeName;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.UserReference;
import com.orchestranetworks.service.directory.DirectoryHandler;

/**
 * The home page blocks of 1.32.0 that read one EBX table, with the user's own session, like {@link HomePageData}:
 * <ul>
 * <li>{@code recent}: the records created or changed lately, by anyone or by the user;</li>
 * <li>{@code due}: the records whose date falls in the next days, and those past it;</li>
 * <li>{@code chart}: the number of records by value of a field, or by month (of a date field, or of their creation);</li>
 * <li>{@code suspects}: the suspect pairs Match and Merge has left to decide on a table;</li>
 * <li>{@code map}: the records on a map, by their latitude and longitude fields.</li>
 * </ul>
 * Each answer is kept like the others ({@link HomePageCache}) and given again while the table has not changed.
 */
final class HomePageBlocks
{
	/** Records looked at, at most, by the recent block (the newest first). */
	static final int RECENT_SCAN = 2_000;
	static final int MAX_POINTS = 1_000;
	static final int MAX_GROUPS = 8;
	private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;

	private HomePageBlocks()
	{
	}

	static int clamp(final JsonNode pBlock, final String pKey, final int pMin, final int pMax, final int pDefault)
	{
		final JsonNode v = pBlock.get(pKey);
		final int n = v == null || !v.canConvertToInt() ? pDefault : v.asInt();
		return Math.max(pMin, Math.min(pMax, n));
	}

	/* ===================== recent ===================== */

	static ObjectNode recent(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		final AdaptationTable table = HomePageData.table(pRepository, pSession, pBlock);
		final long now = System.currentTimeMillis();
		// the period moves with the hour: an answer is not kept past it
		final String key = HomePageData.key(pSession, pLocale, "recent", pBlock) + '\u0001' + now / 3_600_000L;
		return ((ObjectNode) HomePageCache.compute(key, HomePageData.stamp(table), now, HomePageCache.maxAgeMillis(),
			() -> HomePageBlocks.readRecent(pSession, table, pBlock, pLocale, now))).deepCopy();
	}

	private static ObjectNode readRecent(final Session pSession, final AdaptationTable pTable, final JsonNode pBlock, final Locale pLocale, final long pNow)
	{
		final boolean created = "created".equals(pBlock.path("what").asText(""));
		final boolean mine = "me".equals(pBlock.path("who").asText(""));
		final int days = HomePageBlocks.clamp(pBlock, "days", 1, 366, 7);
		final int max = HomePageBlocks.clamp(pBlock, "max", 1, HomePageData.MAX_ROWS, 8);
		final List<SchemaNode> cols = HomePageBlocks.columns(pTable, pSession, pBlock);
		final String col = created ? "creation_time" : "update_time";
		final String sql = "select t.\"$adaptation\" from \"" + pTable.getTablePath().format() + "\" t where t.\"ebx-metadata\".\"system\".\"" + col
			+ "\" >= ? order by t.\"ebx-metadata\".\"system\".\"" + col + "\" desc";
		final Query<Tuple> query = pTable.getContainerAdaptation().createQuery(sql);
		query.setSession(pSession);
		query.setParameter(0, new Date(pNow - days * 86_400_000L));
		query.setFetchSize(200);
		final ObjectNode out = LayoutStore.json().createObjectNode();
		out.put("tableLabel", pTable.getTableNode().getLabel(pLocale));
		out.set("fields", HomePageData.fields(pTable, pSession, pLocale));
		final ArrayNode rows = out.putArray("rows");
		final UserReference me = pSession.getUserReference();
		final DirectoryHandler dir = HomePageBlocks.directory(pTable);
		final Map<String, String> names = new HashMap<String, String>();
		int total = 0;
		int seen = 0;
		boolean cut = false;
		try (QueryResult<Tuple> result = query.getResult())
		{
			for (final Tuple t : result)
			{
				if (++seen > HomePageBlocks.RECENT_SCAN)
				{
					cut = true;
					break;
				}
				final Adaptation r = t.get(0, Adaptation.class);
				if (r == null)
				{
					continue;
				}
				final UserReference who = created ? r.getCreator() : r.getLastUser();
				if (mine && (who == null || !who.equals(me)))
				{
					continue;
				}
				total++;
				if (rows.size() < max)
				{
					final ObjectNode row = HomePageBlocks.row(rows, r, cols, pSession, pLocale);
					final Date when = created ? r.getTimeOfCreation() : r.getTimeOfLastModification();
					if (when != null)
					{
						row.put("t", when.getTime());
					}
					if (who != null)
					{
						row.put("by", HomePageBlocks.name(dir, who, pLocale, names));
						row.put("me", who.equals(me));
					}
				}
			}
		}
		catch (final QueryPermissionException ex)
		{
			throw new IllegalArgumentException("denied");
		}
		out.put("total", total);
		if (cut)
		{
			out.put("cut", true);
		}
		return out;
	}

	/* ===================== due ===================== */

	static ObjectNode due(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		final AdaptationTable table = HomePageData.table(pRepository, pSession, pBlock);
		final LocalDate today = LocalDate.now();
		final String key = HomePageData.key(pSession, pLocale, "due", pBlock) + '\u0001' + today;
		return ((ObjectNode) HomePageCache.compute(key, HomePageData.stamp(table), System.currentTimeMillis(), HomePageCache.maxAgeMillis(),
			() -> HomePageBlocks.readDue(pSession, table, pBlock, pLocale, today))).deepCopy();
	}

	/** The XPath of the due block: a date in the next days (and, unless told otherwise, before today), then the block's own filter. */
	static String duePredicate(final String pField, final boolean pDateTime, final LocalDate pToday, final int pDays, final boolean pLate, final String pPred)
	{
		final String until = HomePageBlocks.literal(pToday.plusDays(pDays + 1L), pDateTime);
		String p = "osd:is-not-null(" + pField + ") and date-less-than(" + pField + ", '" + until + "')";
		if (!pLate)
		{
			p += " and not(date-less-than(" + pField + ", '" + HomePageBlocks.literal(pToday, pDateTime) + "'))";
		}
		final String own = pPred == null ? "" : pPred.trim();
		return own.isEmpty() ? p : "(" + p + ") and (" + own + ")";
	}

	static String latePredicate(final String pField, final boolean pDateTime, final LocalDate pToday, final String pPred)
	{
		final String p = "osd:is-not-null(" + pField + ") and date-less-than(" + pField + ", '" + HomePageBlocks.literal(pToday, pDateTime) + "')";
		final String own = pPred == null ? "" : pPred.trim();
		return own.isEmpty() ? p : "(" + p + ") and (" + own + ")";
	}

	static String literal(final LocalDate pDay, final boolean pDateTime)
	{
		return pDateTime ? pDay.format(HomePageBlocks.DAY) + "T00:00:00" : pDay.format(HomePageBlocks.DAY);
	}

	private static ObjectNode readDue(final Session pSession, final AdaptationTable pTable, final JsonNode pBlock, final Locale pLocale, final LocalDate pToday)
	{
		final SchemaNode field = HomePageData.field(pTable, pSession, pBlock.path("field").asText(""));
		if (field == null || !Date.class.isAssignableFrom(field.getOccurrencesJavaClass()))
		{
			throw new IllegalArgumentException("Choose a date field of the table");
		}
		final boolean dateTime = SchemaTypeName.XS_DATETIME.equals(field.getXsTypeName());
		final int days = HomePageBlocks.clamp(pBlock, "days", 0, 3650, 30);
		final boolean late = pBlock.path("late").asBoolean(true);
		final String pred = pBlock.path("pred").asText("");
		final String path = HomePageData.rel(field);
		final ObjectNode out = LayoutStore.json().createObjectNode();
		out.put("tableLabel", pTable.getTableNode().getLabel(pLocale));
		out.put("fieldLabel", field.getLabel(pLocale));
		out.set("fields", HomePageData.fields(pTable, pSession, pLocale));
		out.put("today", pToday.format(HomePageBlocks.DAY));
		final Request request = pTable.createRequest();
		request.setSession(pSession);
		request.setXPathFilter(HomePageBlocks.duePredicate(path, dateTime, pToday, days, late, pred));
		final RequestSortCriteria sort = new RequestSortCriteria();
		sort.add(field.getPathInAdaptation(), true);
		request.setSortCriteria(sort);
		final List<SchemaNode> cols = HomePageBlocks.columns(pTable, pSession, pBlock);
		final int max = HomePageBlocks.clamp(pBlock, "max", 1, HomePageData.MAX_ROWS, 8);
		final ArrayNode rows = out.putArray("rows");
		final RequestResult result = request.execute();
		try
		{
			out.put("total", result.getSize());
			for (Adaptation r = result.nextAdaptation(); r != null && rows.size() < max; r = result.nextAdaptation())
			{
				final ObjectNode row = HomePageBlocks.row(rows, r, cols, pSession, pLocale);
				if (!HomePageData.hidden(pSession, field, r))
				{
					final Object v = r.get(field);
					if (v instanceof Date)
					{
						row.put("d", ((Date) v).toInstant().atZone(ZoneId.systemDefault()).toLocalDate().format(HomePageBlocks.DAY));
					}
				}
			}
		}
		finally
		{
			result.close();
		}
		if (late)
		{
			final Request past = pTable.createRequest();
			past.setSession(pSession);
			past.setXPathFilter(HomePageBlocks.latePredicate(path, dateTime, pToday, pred));
			final RequestResult r = past.execute();
			try
			{
				out.put("late", r.getSize());
			}
			finally
			{
				r.close();
			}
		}
		return out;
	}

	/* ===================== chart ===================== */

	static ObjectNode chart(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		final AdaptationTable table = HomePageData.table(pRepository, pSession, pBlock);
		final String key = HomePageData.sharedKey(pSession, table, pLocale, "chart", pBlock) + '\u0001' + YearMonth.now();
		return ((ObjectNode) HomePageCache.compute(key, HomePageData.stamp(table), System.currentTimeMillis(), HomePageCache.maxAgeMillis(),
			() -> HomePageBlocks.readChart(pSession, table, pBlock, pLocale))).deepCopy();
	}

	/** The groups of a chart by value: the largest first, the rest gathered under one "others" entry (label null). */
	static List<Object[]> top(final Map<String, Integer> pCounts, final int pMax)
	{
		final List<Map.Entry<String, Integer>> all = new ArrayList<Map.Entry<String, Integer>>(pCounts.entrySet());
		Collections.sort(all, (a, b) -> b.getValue().intValue() != a.getValue().intValue() ? b.getValue().intValue() - a.getValue().intValue() : a.getKey().compareTo(b.getKey()));
		final List<Object[]> out = new ArrayList<Object[]>();
		int others = 0;
		for (int i = 0; i < all.size(); i++)
		{
			if (i < pMax)
			{
				out.add(new Object[] { all.get(i).getKey(), all.get(i).getValue() });
			}
			else
			{
				others += all.get(i).getValue().intValue();
			}
		}
		if (others > 0)
		{
			out.add(new Object[] { null, Integer.valueOf(others) });
		}
		return out;
	}

	/** The months of a chart by month, oldest first, ending with pLast: "yyyy-MM". */
	static List<String> months(final YearMonth pLast, final int pCount)
	{
		final List<String> out = new ArrayList<String>();
		for (int i = pCount - 1; i >= 0; i--)
		{
			out.add(pLast.minusMonths(i).toString());
		}
		return out;
	}

	/**
	 * The last month of a chart by month: the current one, or, when records are dated later (start dates, deadlines), the
	 * latest month that holds one, at most count - 1 months ahead so the current month stays in the chart.
	 */
	static YearMonth windowEnd(final YearMonth pNow, final YearMonth pLatest, final int pCount)
	{
		if (pLatest == null || !pLatest.isAfter(pNow))
		{
			return pNow;
		}
		final YearMonth cap = pNow.plusMonths(Math.max(0, pCount - 1));
		return pLatest.isAfter(cap) ? cap : pLatest;
	}

	private static ObjectNode readChart(final Session pSession, final AdaptationTable pTable, final JsonNode pBlock, final Locale pLocale)
	{
		final boolean byMonth = "month".equals(pBlock.path("by").asText(""));
		final SchemaNode field = HomePageData.field(pTable, pSession, pBlock.path("field").asText(""));
		if (!byMonth && field == null)
		{
			throw new IllegalArgumentException("Choose the field to count by");
		}
		if (byMonth && field != null && !Date.class.isAssignableFrom(field.getOccurrencesJavaClass()))
		{
			throw new IllegalArgumentException("A chart by month needs a date field, or none (the creation date)");
		}
		final int monthCount = HomePageBlocks.clamp(pBlock, "months", 3, 36, 12);
		final Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
		final ObjectNode out = LayoutStore.json().createObjectNode();
		out.put("tableLabel", pTable.getTableNode().getLabel(pLocale));
		out.set("fields", HomePageData.fields(pTable, pSession, pLocale));
		if (field != null)
		{
			out.put("fieldLabel", field.getLabel(pLocale));
		}
		final Request request = HomePageData.request(pTable, pSession, pBlock);
		final RequestResult result = request.execute();
		int scanned = 0;
		try
		{
			out.put("total", result.getSize());
			for (Adaptation r = result.nextAdaptation(); r != null && scanned < HomePageData.MAX_SCAN; r = result.nextAdaptation())
			{
				scanned++;
				if (field != null && HomePageData.hidden(pSession, field, r))
				{
					continue;
				}
				if (byMonth)
				{
					final Object v = field == null ? r.getTimeOfCreation() : r.get(field);
					if (v instanceof Date)
					{
						final String m = YearMonth.from(((Date) v).toInstant().atZone(ZoneId.systemDefault())).toString();
						final Integer n = counts.get(m);
						counts.put(m, Integer.valueOf(n == null ? 1 : n.intValue() + 1));
					}
				}
				else
				{
					final String label = HomePageData.display(r, field, pLocale, pSession);
					final String k = label.isEmpty() ? "\u0000" : label;
					final Integer n = counts.get(k);
					counts.put(k, Integer.valueOf(n == null ? 1 : n.intValue() + 1));
				}
			}
		}
		finally
		{
			result.close();
		}
		out.put("scanned", scanned);
		out.put("by", byMonth ? "month" : "value");
		final ArrayNode groups = out.putArray("groups");
		if (byMonth)
		{
			YearMonth latest = null;
			for (final String m : counts.keySet())
			{
				final YearMonth y = YearMonth.parse(m);
				latest = latest == null || y.isAfter(latest) ? y : latest;
			}
			for (final String m : HomePageBlocks.months(HomePageBlocks.windowEnd(YearMonth.now(), latest, monthCount), monthCount))
			{
				final Integer n = counts.get(m);
				groups.addObject().put("m", m).put("n", n == null ? 0 : n.intValue());
			}
		}
		else
		{
			for (final Object[] g : HomePageBlocks.top(counts, HomePageBlocks.clamp(pBlock, "groups", 2, 20, HomePageBlocks.MAX_GROUPS)))
			{
				final ObjectNode o = groups.addObject();
				if (g[0] == null)
				{
					o.put("others", true);
				}
				else if ("\u0000".equals(g[0]))
				{
					o.put("empty", true);
				}
				else
				{
					o.put("l", (String) g[0]);
				}
				o.put("n", ((Integer) g[1]).intValue());
			}
		}
		return out;
	}

	/* ===================== suspects ===================== */

	/** The name of the metadata dataset Match and Merge keeps next to a matched table: {@code <dataset>_<table>_MDS}. */
	static String metadataDataset(final String pDataset, final String pTablePath)
	{
		final String t = pTablePath.substring(pTablePath.lastIndexOf('/') + 1);
		return pDataset + "_" + t + "_MDS";
	}

	/**
	 * The tiles of an explorer, every variant, each id once, as [{id, l}] with the label in the locale (else en-US, else the
	 * first one, else the id): what a suspects block may open the explorer on.
	 */
	static ArrayNode explorerTiles(final JsonNode pExplorer, final Locale pLocale)
	{
		final ArrayNode out = LayoutStore.json().createArrayNode();
		final java.util.Set<String> seen = new java.util.HashSet<String>();
		for (final JsonNode v : pExplorer.path("variants"))
		{
			for (final JsonNode t : v.path("layout").path("tiles"))
			{
				final String id = t.path("id").asText("");
				if (id.isEmpty() || !seen.add(id))
				{
					continue;
				}
				final JsonNode lab = t.path("label");
				String l = lab.path(pLocale.toLanguageTag()).asText("");
				if (l.isEmpty())
				{
					l = lab.path("en-US").asText("");
				}
				if (l.isEmpty() && lab.size() > 0)
				{
					l = lab.elements().next().asText("");
				}
				out.addObject().put("id", id).put("l", l.isEmpty() ? id : l);
			}
		}
		return out;
	}

	/** The add-on's table of suspect pairs on 6.3 (every row is a pair to decide). */
	static final String SUSPECTED = "/root/Suspected";
	/** The table of the add-on before 6.3: one row per pair of the matching runs, a suspect when {@code lastResult} is 1. */
	static final String MATCHING_RESULT = "/root/MatchingResult";
	/** The rows of {@link #MATCHING_RESULT} that are suspects (the rule the explorer and the FastTrack dashboards use). */
	static final String SUSPECT_ROWS = "./lastResult = 1";

	/**
	 * Where the suspect pairs are in a metadata dataset: {@code Suspected} when it has that table (Match and Merge 6.3, which
	 * also keeps {@code MatchingResult}), else {@code MatchingResult} (6.2), else none.
	 */
	static String suspectTable(final java.util.function.Predicate<String> pHasTable)
	{
		if (pHasTable.test(HomePageBlocks.SUSPECTED))
		{
			return HomePageBlocks.SUSPECTED;
		}
		return pHasTable.test(HomePageBlocks.MATCHING_RESULT) ? HomePageBlocks.MATCHING_RESULT : null;
	}

	/** The predicate that keeps the suspect rows of that table, or null when every row is one. */
	static String suspectPredicate(final String pTable)
	{
		return HomePageBlocks.MATCHING_RESULT.equals(pTable) ? HomePageBlocks.SUSPECT_ROWS : null;
	}

	static ObjectNode suspects(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		// the business table first: the add-on's metadata is readable by users who may not read the table itself
		final AdaptationTable table = HomePageData.table(pRepository, pSession, pBlock);
		final Adaptation dataset = table.getContainerAdaptation();
		final String name = HomePageBlocks.metadataDataset(dataset.getAdaptationName().getStringName(), table.getTablePath().format());
		final Adaptation mds = dataset.getHome().findAdaptationOrNull(AdaptationName.forName(name));
		final String path = mds == null ? null : HomePageBlocks.suspectTable(p -> {
			final SchemaNode n = mds.getSchemaNode().getNode(Path.parse(p));
			return n != null && n.isTableNode();
		});
		if (path == null)
		{
			throw new IllegalArgumentException("Match and Merge is not active on this table (no dataset " + name + ")");
		}
		final SchemaNode node = mds.getSchemaNode().getNode(Path.parse(path));
		if (pSession.getPermissions().getAdaptationAccessPermission(mds).isHidden() || HomePageData.hidden(pSession, node, mds))
		{
			throw new IllegalArgumentException("denied");
		}
		final String predicate = HomePageBlocks.suspectPredicate(path);
		if (predicate != null)
		{
			// a filter on a field the session may not read throws instead of answering nothing
			final SchemaNode last = node.getTableOccurrenceRootNode().getNode(Path.parse("./lastResult"));
			if (last == null || pSession.getPermissions().getNodeAccessPermission(last, mds).isHidden())
			{
				throw new IllegalArgumentException("denied");
			}
		}
		final AdaptationTable suspected = mds.getTable(node.getPathInSchema());
		final String key = HomePageData.key(pSession, pLocale, "suspects", pBlock);
		return ((ObjectNode) HomePageCache.compute(key, HomePageData.stamp(suspected), System.currentTimeMillis(), HomePageCache.maxAgeMillis(), () -> {
			final Request request = suspected.createRequest();
			if (predicate != null)
			{
				request.setXPathFilter(predicate);
			}
			request.setSession(pSession);
			final RequestResult r = request.execute();
			try
			{
				final ObjectNode out = LayoutStore.json().createObjectNode();
				out.put("n", r.getSize());
				out.put("mds", name);
				out.put("mdsTable", path);
				if (predicate != null)
				{
					out.put("pred", predicate);
				}
				out.put("tableLabel", table.getTableNode().getLabel(pLocale));
				return out;
			}
			finally
			{
				r.close();
			}
		})).deepCopy();
	}

	/* ===================== map ===================== */

	static ObjectNode map(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		final AdaptationTable table = HomePageData.table(pRepository, pSession, pBlock);
		final String key = HomePageData.key(pSession, pLocale, "map", pBlock);
		return ((ObjectNode) HomePageCache.compute(key, HomePageData.stamp(table), System.currentTimeMillis(), HomePageCache.maxAgeMillis(),
			() -> HomePageBlocks.readMap(pSession, table, pBlock, pLocale))).deepCopy();
	}

	/** A coordinate from a field's value (a number, or a text that holds one), or null when it is none or out of range. */
	static Double coordinate(final Object pValue, final double pLimit)
	{
		Double d = null;
		if (pValue instanceof Number)
		{
			d = Double.valueOf(((Number) pValue).doubleValue());
		}
		else if (pValue instanceof String)
		{
			try
			{
				d = Double.valueOf(new BigDecimal(((String) pValue).trim().replace(',', '.')).doubleValue());
			}
			catch (final RuntimeException ex)
			{
				return null;
			}
		}
		return d == null || d.isNaN() || Math.abs(d.doubleValue()) > pLimit ? null : d;
	}

	private static ObjectNode readMap(final Session pSession, final AdaptationTable pTable, final JsonNode pBlock, final Locale pLocale)
	{
		final SchemaNode lat = HomePageData.field(pTable, pSession, pBlock.path("lat").asText(""));
		final SchemaNode lng = HomePageData.field(pTable, pSession, pBlock.path("lng").asText(""));
		if (lat == null || lng == null)
		{
			throw new IllegalArgumentException("Choose the latitude and longitude fields");
		}
		final SchemaNode sub = HomePageData.field(pTable, pSession, pBlock.path("sub").asText(""));
		final int max = HomePageBlocks.clamp(pBlock, "max", 1, HomePageBlocks.MAX_POINTS, 300);
		final ObjectNode out = LayoutStore.json().createObjectNode();
		out.put("tableLabel", pTable.getTableNode().getLabel(pLocale));
		out.set("fields", HomePageData.fields(pTable, pSession, pLocale));
		final ArrayNode points = out.putArray("points");
		final Request request = HomePageData.request(pTable, pSession, pBlock);
		final RequestResult result = request.execute();
		int unplaced = 0;
		try
		{
			out.put("total", result.getSize());
			for (Adaptation r = result.nextAdaptation(); r != null && points.size() < max; r = result.nextAdaptation())
			{
				final Double y = HomePageData.hidden(pSession, lat, r) ? null : HomePageBlocks.coordinate(r.get(lat), 90);
				final Double x = HomePageData.hidden(pSession, lng, r) ? null : HomePageBlocks.coordinate(r.get(lng), 180);
				if (y == null || x == null)
				{
					unplaced++;
					continue;
				}
				final ObjectNode p = points.addObject();
				p.put("n", r.getLabelOrName(pLocale));
				p.put("lat", y.doubleValue());
				p.put("lon", x.doubleValue());
				p.put("pred", r.toXPathPredicateString());
				if (sub != null && !HomePageData.hidden(pSession, sub, r))
				{
					final String s = HomePageData.display(r, sub, pLocale, pSession);
					if (!s.isEmpty())
					{
						p.put("s", s);
					}
				}
			}
		}
		finally
		{
			result.close();
		}
		out.put("unplaced", unplaced);
		return out;
	}

	/* ===================== shared ===================== */

	/** The block's own columns ({@code cols}), fields the user may see only. */
	private static List<SchemaNode> columns(final AdaptationTable pTable, final Session pSession, final JsonNode pBlock)
	{
		final List<SchemaNode> cols = new ArrayList<SchemaNode>();
		for (final JsonNode c : pBlock.path("cols"))
		{
			final SchemaNode n = HomePageData.field(pTable, pSession, c.asText());
			if (n != null && cols.size() < 6)
			{
				cols.add(n);
			}
		}
		return cols;
	}

	private static ObjectNode row(final ArrayNode pRows, final Adaptation pRecord, final List<SchemaNode> pCols, final Session pSession, final Locale pLocale)
	{
		final ObjectNode row = pRows.addObject();
		row.put("pred", pRecord.toXPathPredicateString());
		row.put("label", pRecord.getLabelOrName(pLocale));
		final ArrayNode values = row.putArray("v");
		for (final SchemaNode c : pCols)
		{
			values.add(HomePageData.hidden(pSession, c, pRecord) ? "" : HomePageData.display(pRecord, c, pLocale, pSession));
		}
		return row;
	}

	private static DirectoryHandler directory(final AdaptationTable pTable)
	{
		try
		{
			return DirectoryHandler.getInstance(pTable.getContainerAdaptation().getHome().getRepository());
		}
		catch (final RuntimeException ex)
		{
			return null;
		}
	}

	private static String name(final DirectoryHandler pDir, final UserReference pUser, final Locale pLocale, final Map<String, String> pKnown)
	{
		final String id = pUser.getUserId();
		String n = pKnown.get(id);
		if (n == null)
		{
			try
			{
				n = pDir == null ? null : pDir.displayUser(pUser, pLocale);
			}
			catch (final RuntimeException ex)
			{
				n = null;
			}
			if (n == null || n.trim().isEmpty() || n.startsWith("null "))
			{
				n = n != null && n.startsWith("null ") ? n.substring(5).trim() : id;
			}
			pKnown.put(id, n);
		}
		return n;
	}
}
