package com.on.ebx.layout.designer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.LayoutStore;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.Request;
import com.onwbp.adaptation.RequestResult;
import com.onwbp.adaptation.RequestSortCriteria;
import com.onwbp.base.text.Severity;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.schema.info.SchemaFacetTableRef;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Profile;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.ValidationReport;
import com.orchestranetworks.service.ValidationReportItem;
import com.orchestranetworks.service.ValidationReportItemIterator;
import com.orchestranetworks.service.ValidationReportItemSubjectForAdaptation;
import com.orchestranetworks.service.ValidationReportItemSubjectForTable;
import com.orchestranetworks.ui.view.UICustomViewContext;
import com.orchestranetworks.ui.view.UICustomViewContextFactory;
import com.orchestranetworks.ui.view.UICustomViewKey;
import com.orchestranetworks.ui.view.UICustomViewKeyFactory;
import com.orchestranetworks.ui.view.UITabularView;
import com.orchestranetworks.ui.view.UIView;

/**
 * The data the home page shows from EBX tables, computed on the server with the user's own session and kept for a short
 * time per user ({@link HomePageCache}), keyed by block id. What the user may not see in EBX is not read: a dataspace,
 * a dataset or a table hidden from them answers "denied", a field hidden from them is left out (for the whole table, or
 * record by record when an access rule decides it), and the request carries their session for the records:
 * <ul>
 * <li>{@code records}: the first records of a table, filtered by an XPath predicate, with the columns and sort of a
 * published view or of the block;</li>
 * <li>{@code quality}: data quality indicators of a table: record count, completeness of fields, distribution by a
 * field, validation (records with errors, warnings);</li>
 * <li>{@code tasks}: the workflow work items waiting for the user ({@link HomePageTasks});</li>
 * <li>any block whose items point to EBX data with {@code count: true} (tiles, key figures): the number of records.</li>
 * </ul>
 * Each read is bounded (records shown, records scanned) so that the page stays quick on large tables.
 */
final class HomePageData
{
	/** Records scanned for completeness and distribution. */
	static final int MAX_SCAN = 50_000;
	static final int MAX_ROWS = 50;
	private static final int MAX_DEFAULT_COLS = 6;
	private static final int MAX_GROUPS = 8;
	private static final int MAX_DATASPACES = 120;
	/** Distinct values of the field a quality block breaks down by; the rest goes to "others". */
	private static final int MAX_DISTINCT = 2000;
	/** The blocks that read EBX on the server, by type; the others only count records of their items, when they say so. */
	static final java.util.Set<String> DATA_TYPES = java.util.Collections.unmodifiableSet(new java.util.HashSet<String>(java.util.Arrays.asList("records",
		"quality", "tasks", "launch", "recent", "due", "chart", "suspects", "map")));
	/** {@code -Debx.layoutDesigner.homePage.parallel=false}: the blocks of a page are read one after the other. */
	static final String PARALLEL = "ebx.layoutDesigner.homePage.parallel";
	/** The builder's catalogue of tables, per user. */
	private static final long CATALOGUE_AGE = 300_000L;

	private HomePageData()
	{
	}

	/** {blockId: data} for every data block of the page. Never throws: a block in error carries {"error": "…"}. */
	static ObjectNode compute(final Repository pRepository, final Session pSession, final JsonNode pPage, final boolean pDetail)
	{
		final ObjectNode out = LayoutStore.json().createObjectNode();
		if (pPage == null)
		{
			return out;
		}
		// the standard page and its variants: block ids are unique across them
		final List<JsonNode> all = new ArrayList<JsonNode>();
		all.add(pPage.path("blocks"));
		for (final JsonNode v : pPage.path("variants"))
		{
			all.add(v.path("blocks"));
		}
		final Locale locale = pSession.getLocale();
		// the blocks are independent reads: sent to EBX at the same time, with the user's session
		final List<String> ids = new ArrayList<String>();
		final List<Callable<JsonNode>> tasks = new ArrayList<Callable<JsonNode>>();
		for (final JsonNode blocks : all)
		{
			if (!blocks.isObject())
			{
				continue;
			}
			for (final Iterator<Map.Entry<String, JsonNode>> it = blocks.fields(); it.hasNext();)
			{
				final Map.Entry<String, JsonNode> e = it.next();
				final JsonNode b = e.getValue();
				final String type = b.path("type").asText();
				if (!HomePageData.DATA_TYPES.contains(type) && !HomePageExt.is(type) && !b.path("items").isArray())
				{
					continue;
				}
				final String id = e.getKey();
				ids.add(id);
				tasks.add(() -> HomePageData.block(pRepository, pSession, id, b, type, locale, pDetail));
			}
		}
		final List<JsonNode> results = HomePageData.together(tasks);
		for (int i = 0; i < ids.size(); i++)
		{
			if (results.get(i) != null)
			{
				out.set(ids.get(i), results.get(i));
			}
		}
		return out;
	}

	/** The tasks at the same time on the home pages' own pool, or one after the other when the property says so. Tasks do not throw. */
	private static <T> List<T> together(final List<Callable<T>> pTasks)
	{
		if (pTasks.size() > 1 && !"false".equalsIgnoreCase(System.getProperty(HomePageData.PARALLEL)))
		{
			return HomePagePool.all(pTasks);
		}
		final List<T> out = new ArrayList<T>();
		for (final Callable<T> t : pTasks)
		{
			try
			{
				out.add(t.call());
			}
			catch (final RuntimeException ex)
			{
				throw ex;
			}
			catch (final Exception ex)
			{
				throw new IllegalStateException(ex);
			}
		}
		return out;
	}

	/** The data of one block, or {"error": …}; null for a block that shows none. Never throws. */
	private static JsonNode block(final Repository pRepository, final Session pSession, final String pId, final JsonNode pBlock, final String pType,
		final Locale pLocale, final boolean pDetail)
	{
		try
		{
			if ("records".equals(pType))
			{
				return HomePageData.records(pRepository, pSession, pBlock, pLocale);
			}
			if ("quality".equals(pType))
			{
				return HomePageData.quality(pRepository, pSession, pBlock, pLocale);
			}
			if ("tasks".equals(pType))
			{
				return HomePageTasks.read(pRepository, pSession, pBlock, pLocale);
			}
			if ("launch".equals(pType))
			{
				return HomePageLaunch.read(pRepository, pSession, pBlock, pLocale);
			}
			if ("recent".equals(pType))
			{
				return HomePageBlocks.recent(pRepository, pSession, pBlock, pLocale);
			}
			if ("due".equals(pType))
			{
				return HomePageBlocks.due(pRepository, pSession, pBlock, pLocale);
			}
			if ("chart".equals(pType))
			{
				return HomePageBlocks.chart(pRepository, pSession, pBlock, pLocale);
			}
			if ("suspects".equals(pType))
			{
				return HomePageBlocks.suspects(pRepository, pSession, pBlock, pLocale);
			}
			if ("map".equals(pType))
			{
				return HomePageBlocks.map(pRepository, pSession, pBlock, pLocale);
			}
			if (HomePageExt.is(pType))
			{
				try
				{
					return HomePageExt.read(pSession, pBlock, pType, pLocale);
				}
				catch (final LinkageError ex)
				{
					// the server's lib holds a runtime jar older than 1.32.0
					throw new IllegalStateException("the Layout Designer runtime jar in the server's lib is older than this module: " + ex);
				}
			}
			return HomePageData.counts(pRepository, pSession, pBlock.path("items"));
		}
		catch (final RuntimeException ex)
		{
			final String message = String.valueOf(ex.getMessage() == null ? ex : ex.getMessage());
			final boolean plain = "denied".equals(message) || "source".equals(message);
			if (!plain)
			{
				LoggingCategory.getKernel().info("[layout-designer] home page block " + pId + ": " + ex);
			}
			// the reason (a dataspace or a table name, a predicate) is for those who build the page
			return LayoutStore.json().createObjectNode().put("error", plain || pDetail ? message : "unavailable");
		}
	}

	/* ===================== the table a block reads ===================== */

	/** The table named by a block (ds, dataset, table), or an exception whose message the page shows. */
	static AdaptationTable table(final Repository pRepository, final Session pSession, final JsonNode pSrc)
	{
		final String ds = pSrc.path("ds").asText("").trim();
		final String set = pSrc.path("dataset").asText("").trim();
		String path = pSrc.path("table").asText("").trim();
		if (ds.isEmpty() || set.isEmpty() || path.isEmpty())
		{
			throw new IllegalArgumentException("source");
		}
		if (!path.startsWith("/"))
		{
			path = "/" + path;
		}
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(ds));
		if (home == null)
		{
			throw new IllegalArgumentException("Dataspace not found: " + ds);
		}
		if (pSession.getPermissions().getHomeAccessPermission(home).isHidden())
		{
			throw new IllegalArgumentException("denied");
		}
		final Adaptation dataset = home.findAdaptationOrNull(AdaptationName.forName(set));
		if (dataset == null)
		{
			throw new IllegalArgumentException("Dataset not found: " + ds + " / " + set);
		}
		if (pSession.getPermissions().getAdaptationAccessPermission(dataset).isHidden())
		{
			throw new IllegalArgumentException("denied");
		}
		final SchemaNode node = dataset.getSchemaNode().getNode(Path.parse(path));
		if (node == null || !node.isTableNode())
		{
			throw new IllegalArgumentException("Table not found: " + path);
		}
		// the session on a request filters records, not a table the user may not see at all
		if (HomePageData.hidden(pSession, node, dataset))
		{
			throw new IllegalArgumentException("denied");
		}
		return dataset.getTable(node.getPathInSchema());
	}

	/** A request on the table with the user's access rules, and the block's XPath predicate, if any. */
	static Request request(final AdaptationTable pTable, final Session pSession, final JsonNode pSrc)
	{
		final Request request = pTable.createRequest();
		request.setSession(pSession);
		final String pred = pSrc.path("pred").asText("").trim();
		if (!pred.isEmpty())
		{
			request.setXPathFilter(pred);
		}
		return request;
	}

	/** True when EBX hides this node from the user, in a dataset or in one record; true as well when it cannot be told. */
	static boolean hidden(final Session pSession, final SchemaNode pNode, final Adaptation pDatasetOrRecord)
	{
		try
		{
			return pSession.getPermissions().getNodeAccessPermission(pNode, pDatasetOrRecord).isHidden();
		}
		catch (final RuntimeException ex)
		{
			return true;
		}
	}

	/** When the table last changed: what a kept answer is compared with. */
	static long stamp(final AdaptationTable pTable)
	{
		try
		{
			final Date d = pTable.getLastModificationDate();
			return d == null ? 0L : d.getTime();
		}
		catch (final RuntimeException ex)
		{
			return 0L;
		}
	}

	static String key(final Session pSession, final Locale pLocale, final String pKind, final JsonNode pBlock)
	{
		final String user = pSession.getUserReference() == null ? "" : pSession.getUserReference().getUserId();
		return user + '\u0001' + pLocale + '\u0001' + pKind + '\u0001' + pBlock;
	}

	/**
	 * The key of an answer that users may share: the user's own unless EBX shows them EVERY record of the table (it counts
	 * them with the user's session and without and finds the same number); then every such user who is denied the same
	 * fields of the table in the dataset shares one computation. A hundred users opening the same quality block cost one
	 * scan instead of a hundred (the explorer shares its answers the same way). The computation still applies the
	 * per-record checks of the user who computes it: a rule that hides a field on some records to one user only, and not
	 * to another who sees the same records and fields, is not told apart.
	 */
	static String sharedKey(final Session pSession, final AdaptationTable pTable, final Locale pLocale, final String pKind, final JsonNode pBlock)
	{
		return HomePageData.scope(pSession, pTable) + '\u0001' + pLocale + '\u0001' + pKind + '\u0001' + pBlock;
	}

	static String scope(final Session pSession, final AdaptationTable pTable)
	{
		final String user = pSession.getUserReference() == null ? "" : pSession.getUserReference().getUserId();
		if (pTable == null)
		{
			return "user\u0002" + user;
		}
		final Adaptation dataset = pTable.getContainerAdaptation();
		final String where = dataset.getHome().getKey().getName() + '|' + dataset.getAdaptationName().getStringName() + '|' + pTable.getTablePath().format();
		final long stamp = HomePageData.stamp(pTable);
		// asked again when the table changes or after the cache's age, like every answer: rights are never kept longer
		final Object all = HomePageCache.compute("sees-all\u0001" + user + '\u0001' + where, stamp, System.currentTimeMillis(), HomePageCache.maxAgeMillis(),
			() -> Boolean.valueOf(HomePageData.size(pTable, pSession) == HomePageData.size(pTable, null)));
		if (!Boolean.TRUE.equals(all))
		{
			return "user\u0002" + user;
		}
		final StringBuilder denied = new StringBuilder();
		HomePageData.denied(pTable.getTableOccurrenceRootNode(), dataset, pSession, denied);
		return "all\u0002" + where + '\u0002' + denied;
	}

	/** The paths of the nodes of the table the user may not see in the dataset, in the model's order. */
	private static void denied(final SchemaNode pNode, final Adaptation pDataset, final Session pSession, final StringBuilder pOut)
	{
		for (final SchemaNode child : pNode.getNodeChildren())
		{
			if (HomePageData.hidden(pSession, child, pDataset))
			{
				pOut.append(child.getPathInAdaptation().format()).append(';');
			}
			else if (child.isComplex() && !child.isAssociationNode())
			{
				HomePageData.denied(child, pDataset, pSession, pOut);
			}
		}
	}

	private static int size(final AdaptationTable pTable, final Session pSession)
	{
		final Request r = pTable.createRequest();
		if (pSession != null)
		{
			r.setSession(pSession);
		}
		final RequestResult rr = r.execute();
		try
		{
			return rr.getSize();
		}
		finally
		{
			rr.close();
		}
	}

	/** The field of the table at this path, or null: none, not a simple field, or hidden from the user in this dataset. */
	static SchemaNode field(final AdaptationTable pTable, final Session pSession, final String pPath)
	{
		if (pPath == null || pPath.trim().isEmpty())
		{
			return null;
		}
		String p = pPath.trim();
		if (p.startsWith("/"))
		{
			p = "." + p;
		}
		else if (!p.startsWith("./"))
		{
			p = "./" + p;
		}
		try
		{
			final SchemaNode n = pTable.getTableOccurrenceRootNode().getNode(Path.parse(p));
			return n != null && n.isTerminalValue() && !n.isAssociationNode() && !HomePageData.hidden(pSession, n, pTable.getContainerAdaptation()) ? n : null;
		}
		catch (final RuntimeException ex)
		{
			return null;
		}
	}

	/** A field's path as the page writes it: {@code ./a/b}. */
	static String rel(final SchemaNode pNode)
	{
		final String p = pNode.getPathInAdaptation().format();
		return p.startsWith("/") ? "." + p : p.startsWith("./") ? p : "./" + p;
	}

	/** The table's simple fields, for the builder's pickers: [{p, l}]. */
	static ArrayNode fields(final AdaptationTable pTable, final Session pSession, final Locale pLocale)
	{
		final ArrayNode out = LayoutStore.json().createArrayNode();
		HomePageData.fields(pTable.getTableOccurrenceRootNode(), pTable.getContainerAdaptation(), pSession, pLocale, out, "");
		return out;
	}

	private static void fields(final SchemaNode pNode, final Adaptation pDataset, final Session pSession, final Locale pLocale, final ArrayNode pOut,
		final String pPrefix)
	{
		for (final SchemaNode child : pNode.getNodeChildren())
		{
			if (pOut.size() >= 200)
			{
				return;
			}
			if (child.isAssociationNode() || HomePageData.hidden(pSession, child, pDataset))
			{
				continue;
			}
			if (child.isTerminalValue())
			{
				final ObjectNode f = pOut.addObject();
				f.put("p", HomePageData.rel(child));
				f.put("l", pPrefix + child.getLabel(pLocale));
			}
			else if (child.isComplex() && child.getMaxOccurs() <= 1)
			{
				HomePageData.fields(child, pDataset, pSession, pLocale, pOut, pPrefix + child.getLabel(pLocale) + " \u203a ");
			}
		}
	}

	/** The fields shown by default: the first simple, visible fields of the table. */
	static List<SchemaNode> defaultColumns(final AdaptationTable pTable, final Session pSession)
	{
		final List<SchemaNode> out = new ArrayList<SchemaNode>();
		for (final SchemaNode child : pTable.getTableOccurrenceRootNode().getNodeChildren())
		{
			if (out.size() >= HomePageData.MAX_DEFAULT_COLS)
			{
				break;
			}
			if (child.isTerminalValue() && !child.isAssociationNode() && child.getMaxOccurs() <= 1 && !child.getAccessMode().isHidden()
				&& !HomePageData.hidden(pSession, child, pTable.getContainerAdaptation()))
			{
				out.add(child);
			}
		}
		return out;
	}

	/** A value as EBX displays it: enumeration labels, the label of a referenced record, formatted dates and numbers. */
	static String display(final Adaptation pRecord, final SchemaNode pNode, final Locale pLocale, final Session pSession)
	{
		final Object v;
		try
		{
			v = pRecord.get(pNode);
		}
		catch (final RuntimeException ex)
		{
			return "";
		}
		if (v == null)
		{
			return "";
		}
		if (v instanceof Collection)
		{
			final StringBuilder sb = new StringBuilder();
			for (final Object o : (Collection<?>) v)
			{
				if (sb.length() > 0)
				{
					sb.append(", ");
				}
				sb.append(HomePageData.one(pRecord, pNode, o, pLocale, pSession));
			}
			return sb.toString();
		}
		return HomePageData.one(pRecord, pNode, v, pLocale, pSession);
	}

	private static String one(final Adaptation pRecord, final SchemaNode pNode, final Object pValue, final Locale pLocale, final Session pSession)
	{
		final SchemaFacetTableRef fk = pNode.getFacetOnTableReference();
		if (fk != null && pValue instanceof String)
		{
			try
			{
				final AdaptationTable target = fk.getTable(pRecord.createValueContext());
				final Adaptation linked = target == null ? null
					: target.lookupAdaptationByPrimaryKey(com.onwbp.adaptation.PrimaryKey.parseString((String) pValue));
				if (linked != null)
				{
					// a linked record the user may not see: its key, which is the value of the field they do see
					return pSession.getPermissions().getAdaptationAccessPermission(linked).isHidden() ? (String) pValue : linked.getLabelOrName(pLocale);
				}
			}
			catch (final RuntimeException ex)
			{
				// the key itself
			}
		}
		try
		{
			final String s = pNode.displayOccurrence(pValue, true, pRecord.createValueContext(), pLocale);
			return s == null ? String.valueOf(pValue) : s;
		}
		catch (final RuntimeException ex)
		{
			return pValue instanceof BigDecimal ? ((BigDecimal) pValue).toPlainString() : String.valueOf(pValue);
		}
	}

	private static boolean filled(final Adaptation pRecord, final SchemaNode pNode)
	{
		final Object v;
		try
		{
			v = pRecord.get(pNode);
		}
		catch (final RuntimeException ex)
		{
			return false;
		}
		if (v == null)
		{
			return false;
		}
		if (v instanceof String)
		{
			return !((String) v).trim().isEmpty();
		}
		if (v instanceof Collection)
		{
			return !((Collection<?>) v).isEmpty();
		}
		return true;
	}

	/* ===================== records ===================== */

	private static ObjectNode records(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		final AdaptationTable table = HomePageData.table(pRepository, pSession, pBlock);
		final String cacheKey = HomePageData.key(pSession, pLocale, "records", pBlock);
		final long stamp = HomePageData.stamp(table);
		final long now = System.currentTimeMillis();
		final long maxAge = HomePageCache.maxAgeMillis();
		return ((ObjectNode) HomePageCache.compute(cacheKey, stamp, now, maxAge, () -> HomePageData.readRecords(pRepository, pSession, table, pBlock, pLocale)))
			.deepCopy();
	}

	private static ObjectNode readRecords(final Repository pRepository, final Session pSession, final AdaptationTable table, final JsonNode pBlock,
		final Locale pLocale)
	{
		final UICustomViewContext pViews = HomePageData.views(pRepository, pSession);
		final ObjectNode out = LayoutStore.json().createObjectNode();
		out.put("tableLabel", table.getTableNode().getLabel(pLocale));
		out.set("fields", HomePageData.fields(table, pSession, pLocale));
		final Request request = HomePageData.request(table, pSession, pBlock);

		// the published views of the table, and the chosen one: its columns and sort
		final ArrayNode viewList = out.putArray("views");
		UITabularView view = null;
		final String viewKey = pBlock.path("view").asText("").trim();
		if (pViews != null)
		{
			try
			{
				final Iterator<UICustomViewKey> keys = pViews.getCustomViewKeys(table).iterator();
				while (keys.hasNext())
				{
					final UICustomViewKey key = keys.next();
					final UIView def = pViews.getViewDefinition(key);
					if (def == null || !def.isTabular())
					{
						continue;
					}
					final ObjectNode v = viewList.addObject();
					v.put("k", key.format());
					v.put("l", def.getLabel() == null ? key.format() : def.getLabel().formatMessage(pLocale));
					v.put("pub", def.getPublicationName());
				}
				if (!viewKey.isEmpty())
				{
					final UIView def = pViews.getViewDefinition(UICustomViewKeyFactory.parse(viewKey));
					if (def instanceof UITabularView)
					{
						view = (UITabularView) def;
						out.put("viewPub", view.getPublicationName());
					}
				}
			}
			catch (final RuntimeException ex)
			{
				out.put("viewError", String.valueOf(ex.getMessage()));
			}
		}

		// columns: the block's, else the view's, else the first fields; never a field hidden from the user
		final List<SchemaNode> cols = new ArrayList<SchemaNode>();
		for (final JsonNode c : pBlock.path("cols"))
		{
			final SchemaNode n = HomePageData.field(table, pSession, c.asText());
			if (n != null)
			{
				cols.add(n);
			}
		}
		if (cols.isEmpty() && view != null)
		{
			for (final Path p : view.getFieldsPaths())
			{
				final SchemaNode n = HomePageData.field(table, pSession, p.format());
				if (n != null && cols.size() < 12)
				{
					cols.add(n);
				}
			}
		}
		if (cols.isEmpty())
		{
			cols.addAll(HomePageData.defaultColumns(table, pSession));
		}
		// sort: the block's, else the view's
		final SchemaNode sortNode = HomePageData.field(table, pSession, pBlock.path("sort").asText(""));
		if (sortNode != null)
		{
			final RequestSortCriteria sort = new RequestSortCriteria();
			sort.add(sortNode.getPathInAdaptation(), !pBlock.path("desc").asBoolean(false));
			request.setSortCriteria(sort);
		}
		else if (view != null && view.getRequestSortCriteria() != null && view.getRequestSortCriteria().size() > 0)
		{
			request.setSortCriteria(view.getRequestSortCriteria());
		}

		final ArrayNode colsOut = out.putArray("cols");
		for (final SchemaNode n : cols)
		{
			final ObjectNode c = colsOut.addObject();
			c.put("p", HomePageData.rel(n));
			c.put("l", n.getLabel(pLocale));
		}
		final int max = Math.max(1, Math.min(HomePageData.MAX_ROWS, pBlock.path("max").asInt(8)));
		final ArrayNode rows = out.putArray("rows");
		final RequestResult result = request.execute();
		try
		{
			out.put("total", result.getSize());
			int n = 0;
			for (Adaptation r = result.nextAdaptation(); r != null && n < max; r = result.nextAdaptation(), n++)
			{
				final ObjectNode row = rows.addObject();
				row.put("pred", r.toXPathPredicateString());
				row.put("label", r.getLabelOrName(pLocale));
				final ArrayNode values = row.putArray("v");
				for (final SchemaNode c : cols)
				{
					// an access rule may hide a field on some records only
					values.add(HomePageData.hidden(pSession, c, r) ? "" : HomePageData.display(r, c, pLocale, pSession));
				}
			}
		}
		finally
		{
			result.close();
		}
		return out;
	}

	/* ===================== quality ===================== */

	private static ObjectNode quality(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		final AdaptationTable table = HomePageData.table(pRepository, pSession, pBlock);
		final String cacheKey = HomePageData.sharedKey(pSession, table, pLocale, "quality", pBlock);
		final long stamp = HomePageData.stamp(table);
		final long now = System.currentTimeMillis();
		final long maxAge = HomePageCache.maxAgeMillis();
		return ((ObjectNode) HomePageCache.compute(cacheKey, stamp, now, maxAge, () -> HomePageData.readQuality(pSession, table, pBlock, pLocale, stamp, now, maxAge)))
			.deepCopy();
	}

	private static ObjectNode readQuality(final Session pSession, final AdaptationTable table, final JsonNode pBlock, final Locale pLocale, final long stamp,
		final long now, final long maxAge)
	{
		final ObjectNode out = LayoutStore.json().createObjectNode();
		out.put("tableLabel", table.getTableNode().getLabel(pLocale));
		out.set("fields", HomePageData.fields(table, pSession, pLocale));

		final List<SchemaNode> measured = new ArrayList<SchemaNode>();
		for (final JsonNode c : pBlock.path("cfields"))
		{
			final SchemaNode n = HomePageData.field(table, pSession, c.asText());
			if (n != null)
			{
				measured.add(n);
			}
		}
		if (measured.isEmpty())
		{
			measured.addAll(HomePageData.defaultColumns(table, pSession));
		}
		final SchemaNode group = HomePageData.field(table, pSession, pBlock.path("group").asText(""));
		final int[] filledCounts = new int[measured.size()];
		final int[] readable = new int[measured.size()];
		// the breakdown counts raw values; a label is computed once per value, at the end
		final Map<Object, Integer> groups = new LinkedHashMap<Object, Integer>();
		final Map<Object, Adaptation> sample = new HashMap<Object, Adaptation>();
		final Object none = new Object();
		final Object more = new Object();
		final Set<String> scope = new HashSet<String>();
		final boolean validation = pBlock.path("validation").asBoolean(false);
		final boolean filtered = !pBlock.path("pred").asText("").trim().isEmpty();

		int total = 0;
		int scanned = 0;
		final RequestResult result = HomePageData.request(table, pSession, pBlock).execute();
		try
		{
			total = result.getSize();
			for (Adaptation r = result.nextAdaptation(); r != null && scanned < HomePageData.MAX_SCAN; r = result.nextAdaptation())
			{
				scanned++;
				for (int i = 0; i < measured.size(); i++)
				{
					// an access rule may hide a field on some records only: those records are not counted for it
					if (HomePageData.hidden(pSession, measured.get(i), r))
					{
						continue;
					}
					readable[i]++;
					if (HomePageData.filled(r, measured.get(i)))
					{
						filledCounts[i]++;
					}
				}
				if (group != null && !HomePageData.hidden(pSession, group, r))
				{
					Object g;
					try
					{
						g = r.get(group);
					}
					catch (final RuntimeException ex)
					{
						g = null;
					}
					if (g == null || g instanceof String && ((String) g).trim().isEmpty() || g instanceof Collection && ((Collection<?>) g).isEmpty())
					{
						g = none;
					}
					else if (g instanceof Collection)
					{
						g = g.toString();
					}
					if (!groups.containsKey(g) && groups.size() >= HomePageData.MAX_DISTINCT)
					{
						g = more;
					}
					groups.merge(g, Integer.valueOf(1), Integer::sum);
					if (g != none && g != more && !sample.containsKey(g))
					{
						sample.put(g, r);
					}
				}
				if (validation)
				{
					scope.add(r.toXPathPredicateString());
				}
			}
		}
		finally
		{
			result.close();
		}
		out.put("total", total);
		out.put("scanned", scanned);

		final ArrayNode fs = out.putArray("completeness");
		double sum = 0;
		for (int i = 0; i < measured.size(); i++)
		{
			final double pct = readable[i] == 0 ? 0 : 100.0 * filledCounts[i] / readable[i];
			sum += pct;
			final ObjectNode f = fs.addObject();
			f.put("p", HomePageData.rel(measured.get(i)));
			f.put("l", measured.get(i).getLabel(pLocale));
			f.put("pct", Math.round(pct * 10) / 10.0);
		}
		out.put("completenessAvg", measured.isEmpty() ? 0 : Math.round(sum / measured.size() * 10) / 10.0);

		if (group != null)
		{
			out.put("groupLabel", group.getLabel(pLocale));
			final List<Map.Entry<Object, Integer>> sorted = new ArrayList<Map.Entry<Object, Integer>>(groups.entrySet());
			sorted.sort((a, b) -> b.getValue().intValue() - a.getValue().intValue());
			final ArrayNode gs = out.putArray("groups");
			int others = 0;
			int shown = 0;
			for (final Map.Entry<Object, Integer> e : sorted)
			{
				if (e.getKey() != more && shown < HomePageData.MAX_GROUPS)
				{
					String label = "\u2205";
					if (e.getKey() != none)
					{
						label = HomePageData.display(sample.get(e.getKey()), group, pLocale, pSession);
						if (label.isEmpty())
						{
							label = "\u2205";
						}
					}
					final ObjectNode g = gs.addObject();
					g.put("l", label);
					g.put("n", e.getValue().intValue());
					shown++;
				}
				else
				{
					others += e.getValue().intValue();
				}
			}
			if (others > 0)
			{
				final ObjectNode g = gs.addObject();
				g.put("l", "\u2026");
				g.put("n", others);
				g.put("others", true);
			}
		}

		if (validation)
		{
			// a message counts when one of its records is one the user reads here: scanned, or (scan cut short, no filter) not hidden
			final boolean complete = scanned >= total;
			final Report report = HomePageData.reportItems(table, stamp, now, maxAge);
			final int[] counted = HomePageData.tally(report.items, scope, filtered, complete,
				about -> pSession.getPermissions().getAdaptationAccessPermission(about).isHidden());
			final int errors = counted[0];
			final int warnings = counted[1];
			final int recordsInError = counted[2];
			out.put("errors", errors);
			out.put("warnings", warnings);
			out.put("recordsInError", recordsInError);
			if (report.cut)
			{
				// EBX's report stopped recording: the figures are minimums, the compliance a maximum
				out.put("reportCut", true);
			}
			out.put("validPct", total == 0 ? 100 : Math.round(1000.0 * (total - Math.min(total, recordsInError)) / total) / 10.0);
		}
		return out;
	}

	/** Records kept from the validation report of one table, all messages together. */
	static final int MAX_REPORT_RECORDS = 50_000;

	/**
	 * One message of a table's validation report, with the records it is about: one record for a message on a record, the
	 * records EBX names for a message on the table (a uniqueness constraint, a table constraint), none for a message on
	 * the dataset or the table as a whole.
	 */
	static final class ReportItem
	{
		final boolean error;
		final List<Adaptation> records = new ArrayList<Adaptation>();
		final List<String> keys = new ArrayList<String>();

		ReportItem(final boolean pError)
		{
			this.error = pError;
		}

		void add(final Adaptation pRecord, final String pKey)
		{
			this.records.add(pRecord);
			this.keys.add(pKey);
		}
	}

	/**
	 * The messages of a table's validation report, and whether that report is cut: EBX stops recording after a number of
	 * messages and adds a "too many messages" notice, or more records were named than this block keeps
	 * ({@link #MAX_REPORT_RECORDS}). A cut report gives minimums: at least these errors and records in error.
	 */
	static final class Report
	{
		final List<ReportItem> items = new ArrayList<ReportItem>();
		boolean cut;
	}

	/**
	 * Errors, warnings and records in error that a user may see, from the messages of a table's report: {errors, warnings,
	 * records in error}. A message counts once when one of its records is one the user reads here (in {@code pScope}, or,
	 * when the scan was cut short and the block has no filter, a record not hidden from them); a message naming no record
	 * counts unless the block is filtered. A record in error is counted once, whatever the number of its messages.
	 */
	static int[] tally(final List<ReportItem> pItems, final Set<String> pScope, final boolean pFiltered, final boolean pComplete,
		final java.util.function.Predicate<Adaptation> pHidden)
	{
		int errors = 0;
		int warnings = 0;
		final Set<String> inError = new HashSet<String>();
		for (final ReportItem item : pItems)
		{
			final List<String> seen = new ArrayList<String>();
			for (int i = 0; i < item.keys.size(); i++)
			{
				final String key = item.keys.get(i);
				if (pScope.contains(key) || !pFiltered && !pComplete && !pHidden.test(item.records.get(i)))
				{
					seen.add(key);
				}
			}
			if (item.keys.isEmpty() ? pFiltered : seen.isEmpty())
			{
				continue;
			}
			if (item.error)
			{
				errors++;
				inError.addAll(seen);
			}
			else
			{
				warnings++;
			}
		}
		return new int[] { errors, warnings, inError.size() };
	}

	/**
	 * The errors and warnings of the table's validation report, each with its records. Asking EBX for the report of a
	 * table is the costly part of a quality block (it validates the table again and stores the report at each call), and
	 * the report is the same for every user: it is kept once per table, for the cache's maximum age, while the table has
	 * not changed. What a user may see of it is decided by the caller.
	 */
	private static Report reportItems(final AdaptationTable pTable, final long pStamp, final long pNow, final long pMaxAge)
	{
		final Adaptation dataset = pTable.getContainerAdaptation();
		final String cacheKey = "report" + '\u0001' + dataset.getHome().getKey().format() + '\u0001' + dataset.getAdaptationName().getStringName() + '\u0001'
			+ pTable.getTablePath().format();
		return (Report) HomePageCache.compute(cacheKey, pStamp, pNow, pMaxAge, () -> HomePageData.readReport(pTable));
	}

	private static Report readReport(final AdaptationTable pTable)
	{
		final Report out = new Report();
		final ValidationReport report = pTable.getValidationReport();
		final ValidationReportItemIterator items = report.getItemsOfSeverityOrMore(Severity.WARNING);
		int kept = 0;
		while (items.hasNext())
		{
			final ValidationReportItem item = items.nextItem();
			final boolean error = item.isError() || item.isFatal();
			// "too many messages": the notice EBX adds when it stops recording, not a message about the data, but the sign
			// that the report is cut
			if (item.isValidationMessageThresholdItem())
			{
				out.cut = true;
				continue;
			}
			if (!error && !item.isWarning())
			{
				continue;
			}
			final ReportItem one = new ReportItem(error);
			final ValidationReportItemSubjectForAdaptation subject = item.getSubjectForAdaptation();
			final Adaptation about = subject == null ? null : subject.getAdaptation();
			if (about != null && about.isTableOccurrence())
			{
				one.add(about, about.toXPathPredicateString());
				kept++;
			}
			final ValidationReportItemSubjectForTable onTable = about == null ? item.getSubjectForTable() : null;
			if (onTable != null && kept >= HomePageData.MAX_REPORT_RECORDS)
			{
				out.cut = true;
			}
			else if (onTable != null)
			{
				final RequestResult records = onTable.getRecords();
				if (records != null)
				{
					try
					{
						for (Adaptation r = records.nextAdaptation(); r != null; r = records.nextAdaptation())
						{
							if (kept >= HomePageData.MAX_REPORT_RECORDS)
							{
								out.cut = true;
								break;
							}
							one.add(r, r.toXPathPredicateString());
							kept++;
						}
					}
					finally
					{
						records.close();
					}
				}
			}
			out.items.add(one);
		}
		return out;
	}

	/* ===================== counts of items ===================== */

	/** {"counts": [n | null, …]} for the items pointing to EBX data with count: true; null when there is none. */
	private static ObjectNode counts(final Repository pRepository, final Session pSession, final JsonNode pItems)
	{
		final List<Integer> at = new ArrayList<Integer>();
		final List<Callable<JsonNode>> tasks = new ArrayList<Callable<JsonNode>>();
		for (int i = 0; i < pItems.size(); i++)
		{
			final JsonNode it = pItems.get(i);
			if (!"ebx".equals(it.path("kind").asText()) || !it.path("count").asBoolean(false))
			{
				continue;
			}
			at.add(Integer.valueOf(i));
			tasks.add(() -> {
				try
				{
					final AdaptationTable table = HomePageData.table(pRepository, pSession, it);
					final String cacheKey = HomePageData.sharedKey(pSession, table, pSession.getLocale(), "count", it);
					final Object size = HomePageCache.compute(cacheKey, HomePageData.stamp(table), System.currentTimeMillis(), HomePageCache.maxAgeMillis(), () -> {
						final RequestResult result = HomePageData.request(table, pSession, it).execute();
						try
						{
							return Integer.valueOf(result.getSize());
						}
						finally
						{
							result.close();
						}
					});
					return LayoutStore.json().getNodeFactory().numberNode(((Integer) size).intValue());
				}
				catch (final RuntimeException ex)
				{
					return LayoutStore.json().getNodeFactory().textNode("!");
				}
			});
		}
		if (tasks.isEmpty())
		{
			return null;
		}
		final ObjectNode out = LayoutStore.json().createObjectNode();
		final ArrayNode counts = out.putArray("counts");
		for (int k = 0; k < pItems.size(); k++)
		{
			counts.addNull();
		}
		final List<JsonNode> results = HomePageData.together(tasks);
		for (int k = 0; k < at.size(); k++)
		{
			counts.set(at.get(k).intValue(), results.get(k));
		}
		return out;
	}

	/* ===================== the builder's catalogue ===================== */

	/** [{k, l, datasets: [{n, l, tables: [{p, l}]}]}]: the open dataspaces, their datasets and tables, for the pickers. */
	static ArrayNode catalogue(final Repository pRepository, final Session pSession)
	{
		final Locale locale = pSession.getLocale();
		final String cacheKey = (pSession.getUserReference() == null ? "" : pSession.getUserReference().getUserId()) + '\u0001' + locale + '\u0001' + "catalogue";
		final long now = System.currentTimeMillis();
		final Object kept = HomePageCache.get(cacheKey, 0L, now, HomePageData.CATALOGUE_AGE);
		if (kept instanceof ArrayNode)
		{
			return ((ArrayNode) kept).deepCopy();
		}
		// an administrator sees every dataset: no permission is resolved dataset by dataset for them
		final boolean all = pSession.isUserInRole(Profile.ADMINISTRATOR);
		final ArrayNode out = LayoutStore.json().createArrayNode();
		final List<AdaptationHome> homes = new ArrayList<AdaptationHome>();
		HomePageData.collect(pRepository.getReferenceBranch(), homes);
		for (final AdaptationHome home : homes)
		{
			try
			{
				if (!all && pSession.getPermissions().getHomeAccessPermission(home).isHidden())
				{
					continue;
				}
				final ArrayNode datasets = LayoutStore.json().createArrayNode();
				for (final Adaptation dataset : home.findAllRoots())
				{
					try
					{
						if (!all && pSession.getPermissions().getAdaptationAccessPermission(dataset).isHidden())
						{
							continue;
						}
						final ArrayNode tables = LayoutStore.json().createArrayNode();
						HomePageData.tables(dataset.getSchemaNode(), locale, tables);
						if (tables.size() == 0)
						{
							continue;
						}
						final ObjectNode d = datasets.addObject();
						d.put("n", dataset.getAdaptationName().getStringName());
						d.put("l", dataset.getLabelOrName(locale));
						d.set("tables", tables);
					}
					catch (final RuntimeException ex)
					{
						// a dataset whose model does not compile
					}
				}
				if (datasets.size() > 0)
				{
					final ObjectNode s = out.addObject();
					s.put("k", home.getKey().getName());
					s.put("l", home.getLabelOrName(locale));
					s.set("datasets", datasets);
				}
			}
			catch (final RuntimeException ex)
			{
				// skipped
			}
		}
		HomePageCache.put(cacheKey, 0L, now, HomePageData.CATALOGUE_AGE, out.deepCopy());
		return out;
	}

	private static void collect(final AdaptationHome pHome, final List<AdaptationHome> pOut)
	{
		if (pHome == null || pOut.size() >= HomePageData.MAX_DATASPACES || pOut.contains(pHome))
		{
			return;
		}
		if (pHome.isBranch() && pHome.isTechnicalBranch())
		{
			return;
		}
		if (pHome.isBranch() && pHome.isOpenBranch())
		{
			pOut.add(pHome);
		}
		for (final AdaptationHome child : pHome.getBranchChildren())
		{
			HomePageData.collect(child, pOut);
		}
		for (final AdaptationHome version : pHome.getVersionChildren())
		{
			for (final AdaptationHome child : version.getBranchChildren())
			{
				HomePageData.collect(child, pOut);
			}
		}
	}

	private static void tables(final SchemaNode pNode, final Locale pLocale, final ArrayNode pOut)
	{
		for (final SchemaNode child : pNode.getNodeChildren())
		{
			if (child.isTableNode())
			{
				final ObjectNode t = pOut.addObject();
				t.put("p", child.getPathInSchema().format());
				t.put("l", child.getLabel(pLocale));
			}
			else if (child.isComplex() && !child.isTerminalValue())
			{
				HomePageData.tables(child, pLocale, pOut);
			}
		}
	}

	private static UICustomViewContext views(final Repository pRepository, final Session pSession)
	{
		try
		{
			return UICustomViewContextFactory.newCustomViewContext(pRepository, pSession);
		}
		catch (final RuntimeException ex)
		{
			return null;
		}
	}
}
