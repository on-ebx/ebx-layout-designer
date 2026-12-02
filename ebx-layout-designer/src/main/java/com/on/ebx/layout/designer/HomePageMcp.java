package com.on.ebx.layout.designer;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.designer.LayoutMcpTools.Finding;
import com.on.ebx.layout.designer.LayoutMcpTools.Refusal;
import com.on.ebx.layout.runtime.LayoutStore;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.Request;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.service.Session;

/**
 * The home pages through the Layout Designer's MCP server (1.31.0): list, read, check, save, and announcements (add or
 * replace one on a page or on every page, withdraw it). Administrators only, like the rest of the server. A page is
 * checked before any write: the same JSON the builder writes (HOMEPAGE-FORMAT.md).
 */
final class HomePageMcp
{
	/** The components of a page, as {@code www/homepage.js} draws them (a test compares the two lists). */
	static final Set<String> BLOCK_TYPES = Collections.unmodifiableSet(new LinkedHashSet<String>(Arrays.asList("heading", "text", "callout", "divider",
		"spacer", "image", "gallery", "carousel", "video", "iframe", "tiles", "buttons", "links", "hero", "facts", "news", "records", "quality", "tasks", "launch", "recent", "due", "chart", "suspects", "map", "search")));
	/** Blocks whose items may each point at EBX data ({kind: "ebx", ds, dataset, table, pred, count}). */
	/** The blocks that read one table: ds, dataset and table are needed, their fields and filter are checked. */
	static final Set<String> TABLE_BLOCKS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList("records", "quality", "recent", "due", "chart",
		"suspects", "map", "search")));
	private static final Set<String> ITEM_BLOCKS = new HashSet<String>(Arrays.asList("tiles", "buttons", "links", "hero", "facts", "news", "carousel"));

	private final Session session;
	private final Repository repository;
	private final Locale locale;
	private final String serverBase;

	HomePageMcp(final Session pSession, final Repository pRepository, final Locale pLocale, final String pServerBase)
	{
		this.session = pSession;
		this.repository = pRepository;
		this.locale = pLocale;
		this.serverBase = pServerBase == null ? "" : pServerBase;
	}

	private static ObjectNode obj()
	{
		return LayoutStore.json().createObjectNode();
	}

	/** The directory's role names, read once per call (null: no role table, or no server, as in the offline tests). */
	private Set<String> knownRoles;
	private boolean rolesRead;

	private Set<String> knownRoles()
	{
		if (!this.rolesRead)
		{
			this.rolesRead = true;
			try
			{
				this.knownRoles = DirectoryRoles.names(this.repository);
			}
			catch (final RuntimeException ex)
			{
				this.knownRoles = null;
			}
		}
		return this.knownRoles;
	}

	/**
	 * A role as the page expects it: the plain name ("administrator", "everyone", or the role's name). The forms Data
	 * Services and permissions write (Badministrator, Beveryone, R&lt;role&gt;) are what a client is likely to send; a page
	 * would never match them.
	 */
	String plainRole(final String pRole)
	{
		final String r = pRole == null ? "" : pRole.trim();
		if ("Badministrator".equalsIgnoreCase(r))
		{
			return "administrator";
		}
		if ("Beveryone".equalsIgnoreCase(r))
		{
			return "everyone";
		}
		final Set<String> known = this.knownRoles();
		if (r.length() > 1 && r.charAt(0) == 'R' && known != null && !known.contains(r) && known.contains(r.substring(1)))
		{
			return r.substring(1);
		}
		return r;
	}

	/** Warnings for roles a page could never match: written in another form, or absent from the directory. */
	private void checkRoles(final JsonNode pRoles, final String pWhere, final List<Finding> pOut)
	{
		if (pRoles == null || !pRoles.isArray())
		{
			return;
		}
		final Set<String> known = this.knownRoles();
		for (final JsonNode n : pRoles)
		{
			final String r = n.asText("").trim();
			final String plain = this.plainRole(r);
			if (!plain.equals(r))
			{
				pOut.add(new Finding(false, pWhere, "\"" + r + "\" is written as Data Services writes profiles: the page knows roles by name (\"" + plain
					+ "\"); nobody gets it as written"));
			}
			else if (!"administrator".equalsIgnoreCase(r) && !"everyone".equalsIgnoreCase(r) && known != null && !known.contains(r))
			{
				pOut.add(new Finding(false, pWhere, "no role \"" + r + "\" in the directory: nobody holds it"));
			}
		}
	}

	private void installed() throws Refusal
	{
		if (HomePageStore.dataset(this.repository) == null)
		{
			throw new Refusal("NOT_INSTALLED", "The home page table does not exist yet: restart ON EBX once after installing this version of the module.");
		}
	}

	private static JsonNode parse(final String pText)
	{
		if (pText == null || pText.trim().isEmpty())
		{
			return null;
		}
		try
		{
			return LayoutStore.json().readTree(pText);
		}
		catch (final Exception ex)
		{
			return null;
		}
	}

	private static int version(final Adaptation pRow)
	{
		final Object v = pRow == null ? null : pRow.get(HomePageStore.VERSION);
		return v instanceof Integer ? ((Integer) v).intValue() : 0;
	}

	/** The address that opens the page (relative when the server's address is not known). */
	String url(final String pCode)
	{
		try
		{
			return this.serverBase + "/ebx/?branch=Reference&service=" + URLEncoder.encode(LayoutMcpTools.SERVER_NAME + "@" + HomePageServiceDeclaration.SERVICE_NAME, "UTF-8")
				+ "&" + HomePageServiceDeclaration.PAGE_PARAM + "=" + URLEncoder.encode(pCode, "UTF-8");
		}
		catch (final java.io.UnsupportedEncodingException ex)
		{
			return "";
		}
	}

	private String text(final JsonNode pLocalized)
	{
		if (pLocalized == null || pLocalized.isNull())
		{
			return "";
		}
		if (!pLocalized.isObject())
		{
			return pLocalized.asText("");
		}
		final String tag = this.locale == null ? "" : this.locale.toLanguageTag();
		if (!pLocalized.path(tag).asText("").isEmpty())
		{
			return pLocalized.path(tag).asText();
		}
		for (final Iterator<JsonNode> it = pLocalized.elements(); it.hasNext();)
		{
			final String s = it.next().asText("");
			if (!s.isEmpty())
			{
				return s;
			}
		}
		return "";
	}

	private ObjectNode summary(final Adaptation pRow, final long pNow)
	{
		final ObjectNode o = HomePageMcp.obj();
		final String code = pRow.getString(HomePageStore.CODE);
		o.put("code", code);
		o.put("label", pRow.getString(HomePageStore.LABEL));
		o.put("isDefault", Boolean.TRUE.equals(pRow.get(HomePageStore.IS_DEFAULT)));
		o.put("editors", pRow.getString(HomePageStore.EDITORS));
		o.put("version", HomePageMcp.version(pRow));
		o.put("updatedBy", pRow.getString(HomePageStore.UPDATED_BY));
		final Object on = pRow.get(HomePageStore.UPDATED_ON);
		o.put("updatedOn", on instanceof Date ? new SimpleDateFormat("yyyy-MM-dd'T'HH:mm").format((Date) on) : "");
		final JsonNode body = HomePageMcp.parse(pRow.getString(HomePageStore.PAGE));
		o.put("personal", HomePageStore.personalAllowed(body));
		final ArrayNode vs = o.putArray("variants");
		if (body != null)
		{
			for (final JsonNode v : body.path("variants"))
			{
				vs.addObject().put("id", v.path("id").asText()).put("name", this.text(v.get("name"))).set("roles", v.path("roles").deepCopy());
			}
		}
		final ArrayNode an = o.putArray("announcements");
		if (body != null)
		{
			for (final JsonNode a : body.path(HomePageAnnouncements.KEY))
			{
				an.addObject().put("id", a.path("id").asText()).put("level", a.path("level").asText("info")).put("title", this.text(a.get("head")))
					.put("from", a.path("from").asText("")).put("until", a.path("until").asText(""))
					.put("state", HomePageAnnouncements.state(a, pNow, TimeZone.getDefault()));
			}
		}
		o.put("url", this.url(code));
		return o;
	}

	ObjectNode list() throws Refusal
	{
		this.installed();
		final ObjectNode out = HomePageMcp.obj();
		final long now = System.currentTimeMillis();
		final ArrayNode pages = out.putArray("pages");
		for (final Adaptation row : HomePageStore.all(this.repository))
		{
			pages.add(this.summary(row, now));
		}
		out.put("timeZone", TimeZone.getDefault().getID());
		out.put("serviceKey", LayoutMcpTools.SERVER_NAME + "@" + HomePageServiceDeclaration.SERVICE_NAME);
		out.put("pageParameter", HomePageServiceDeclaration.PAGE_PARAM);
		return out;
	}

	ObjectNode get(final String pCode) throws Refusal
	{
		this.installed();
		final Adaptation row = HomePageStore.find(this.repository, pCode);
		if (row == null)
		{
			final ObjectNode out = HomePageMcp.obj();
			out.put("found", false);
			out.put("code", pCode);
			return out;
		}
		final ObjectNode out = this.summary(row, System.currentTimeMillis());
		out.put("found", true);
		final JsonNode body = HomePageMcp.parse(row.getString(HomePageStore.PAGE));
		out.set("page", body == null ? HomePageMcp.obj() : body);
		return out;
	}

	// ----- checks -----------------------------------------------------------------------------------------------------

	List<Finding> check(final JsonNode pPage)
	{
		final List<Finding> out = new ArrayList<Finding>();
		if (pPage == null || !pPage.isObject())
		{
			out.add(new Finding(true, "page", "must be a JSON object"));
			return out;
		}
		try
		{
			final int size = LayoutStore.json().writeValueAsString(pPage).length();
			if (size > HomePageStore.MAX_PAGE_CHARS)
			{
				out.add(new Finding(true, "page", "too big (" + size / 1024 + " KB, at most " + HomePageStore.MAX_PAGE_CHARS / 1024
					+ " KB): use image addresses rather than imported images"));
			}
		}
		catch (final Exception ex)
		{
			out.add(new Finding(true, "page", "cannot be written as JSON"));
		}
		final Map<String, AdaptationTable> tables = new HashMap<String, AdaptationTable>();
		final Set<String> allIds = new HashSet<String>();
		this.checkVersion(pPage, "", out, tables, allIds);
		final Set<String> variantIds = new HashSet<String>();
		final JsonNode variants = pPage.get("variants");
		if (variants != null && !variants.isNull())
		{
			if (!variants.isArray())
			{
				out.add(new Finding(true, "variants", "must be a list"));
			}
			else
			{
				for (int i = 0; i < variants.size(); i++)
				{
					final JsonNode v = variants.get(i);
					final String where = "variants[" + i + "]";
					if (!v.isObject())
					{
						out.add(new Finding(true, where, "must be an object"));
						continue;
					}
					final String id = v.path("id").asText("");
					if (id.isEmpty() || "std".equals(id) || !variantIds.add(id))
					{
						out.add(new Finding(true, where + ".id", id.isEmpty() ? "is required" : "\"" + id + "\" is used twice or reserved"));
					}
					if (!v.path("roles").isArray() || v.path("roles").size() == 0)
					{
						out.add(new Finding(false, where + ".roles", "no role: nobody gets this variant"));
					}
					this.checkRoles(v.get("roles"), where + ".roles", out);
					this.checkVersion(v, where + ".", out, tables, allIds);
				}
			}
		}
		final JsonNode personal = pPage.get("personal");
		if (personal != null && !personal.isNull() && !personal.isBoolean())
		{
			out.add(new Finding(true, "personal", "true or false"));
		}
		final TimeZone zone = TimeZone.getDefault();
		final JsonNode anns = pPage.get(HomePageAnnouncements.KEY);
		for (final String p : HomePageAnnouncements.problems(anns, zone))
		{
			final int colon = p.indexOf(": ");
			out.add(new Finding(true, colon > 0 ? p.substring(0, colon) : HomePageAnnouncements.KEY, colon > 0 ? p.substring(colon + 2) : p));
		}
		for (final String p : HomePageAnnouncements.warnings(anns, System.currentTimeMillis(), zone))
		{
			final int colon = p.indexOf(": ");
			out.add(new Finding(false, colon > 0 ? p.substring(0, colon) : HomePageAnnouncements.KEY, colon > 0 ? p.substring(colon + 2) : p));
		}
		if (anns != null && anns.isArray())
		{
			for (int i = 0; i < anns.size(); i++)
			{
				if (anns.get(i).isObject())
				{
					this.checkRoles(anns.get(i).get("roles"), HomePageAnnouncements.KEY + "[" + i + "].roles", out);
					for (final String k : HomePageAnnouncements.unknownKeys(anns.get(i)))
					{
						out.add(new Finding(false, HomePageAnnouncements.KEY + "[" + i + "]." + k, "unknown setting, ignored"));
					}
				}
			}
		}
		return out;
	}

	/** One version of the page (the standard one, or a variant): rows, blocks, and the EBX data its blocks read. */
	private void checkVersion(final JsonNode pVersion, final String pPrefix, final List<Finding> pOut, final Map<String, AdaptationTable> pTables,
		final Set<String> pAllIds)
	{
		final JsonNode settings = pVersion.get("settings");
		if (settings != null && !settings.isNull() && !settings.isObject())
		{
			pOut.add(new Finding(true, pPrefix + "settings", "must be an object"));
		}
		final JsonNode blocks = pVersion.path("blocks");
		final JsonNode rows = pVersion.path("rows");
		if (!blocks.isMissingNode() && !blocks.isObject())
		{
			pOut.add(new Finding(true, pPrefix + "blocks", "must be an object {id: block}"));
			return;
		}
		if (!rows.isMissingNode() && !rows.isArray())
		{
			pOut.add(new Finding(true, pPrefix + "rows", "must be a list"));
			return;
		}
		final Set<String> placed = new HashSet<String>();
		for (int r = 0; r < rows.size(); r++)
		{
			final JsonNode row = rows.get(r);
			final String where = pPrefix + "rows[" + r + "]";
			final JsonNode cols = row.path("c");
			if (!cols.isArray() || cols.size() == 0)
			{
				pOut.add(new Finding(true, where + ".c", "a list of columns, each a list of block ids"));
				continue;
			}
			if (cols.size() > 4)
			{
				pOut.add(new Finding(true, where + ".c", "at most 4 columns"));
			}
			for (int c = 0; c < cols.size(); c++)
			{
				if (!cols.get(c).isArray())
				{
					pOut.add(new Finding(true, where + ".c[" + c + "]", "a list of block ids"));
					continue;
				}
				for (final JsonNode id : cols.get(c))
				{
					if (!blocks.has(id.asText()))
					{
						pOut.add(new Finding(true, where + ".c[" + c + "]", "names block \"" + id.asText() + "\", which blocks does not have"));
					}
					else if (!placed.add(id.asText()))
					{
						pOut.add(new Finding(true, where + ".c[" + c + "]", "block \"" + id.asText() + "\" is placed twice"));
					}
				}
			}
		}
		for (final Iterator<Map.Entry<String, JsonNode>> it = blocks.fields(); it.hasNext();)
		{
			final Map.Entry<String, JsonNode> e = it.next();
			final String id = e.getKey();
			final JsonNode b = e.getValue();
			final String where = pPrefix + "blocks." + id;
			if (!pAllIds.add(id))
			{
				// the data of a block is kept by its id: two versions may not share one
				pOut.add(new Finding(true, where, "the id \"" + id + "\" is used in another version of the page: give each block its own id"));
			}
			if (!placed.contains(id))
			{
				pOut.add(new Finding(false, where, "not placed in any row: not shown"));
			}
			final String type = b.path("type").asText("");
			if (HomePageExt.is(type))
			{
				// a block of another module: its settings are its own; warn when no module offers it now
				boolean known = true;
				try
				{
					known = com.on.ebx.layout.runtime.HomeComponents.get(HomePageExt.name(type)) != null;
				}
				catch (final LinkageError ex)
				{
					known = false;
				}
				if (!known)
				{
					pOut.add(new Finding(false, where + ".type", "no running module offers the home page block \"" + HomePageExt.name(type)
						+ "\": the page shows nothing there until it does"));
				}
				continue;
			}
			if (!HomePageMcp.BLOCK_TYPES.contains(type))
			{
				pOut.add(new Finding(true, where + ".type", type.isEmpty() ? "is required" : "unknown component \"" + type + "\" (" + String.join(", ", HomePageMcp.BLOCK_TYPES) + ", or ext:<name> for a block of another module)"));
				continue;
			}
			final JsonNode roles = b.get("roles");
			if (roles != null && !roles.isNull() && !roles.isArray())
			{
				pOut.add(new Finding(true, where + ".roles", "a list of role names"));
			}
			this.checkRoles(roles, where + ".roles", pOut);
			if (HomePageMcp.TABLE_BLOCKS.contains(type))
			{
				final AdaptationTable table = this.table(b, where, true, pOut, pTables);
				if (table != null)
				{
					this.fields(table, b, where, pOut);
					this.predicate(table, b, where, pOut);
				}
			}
			if ("tasks".equals(type) || "launch".equals(type))
			{
				this.tasks(b, where, pOut);
			}
			this.required(type, b, where, pOut);
			if (HomePageMcp.ITEM_BLOCKS.contains(type))
			{
				final JsonNode items = b.path("items");
				for (int i = 0; i < items.size(); i++)
				{
					final JsonNode item = items.get(i);
					if ("ebx".equals(item.path("kind").asText()))
					{
						final boolean count = item.path("count").asBoolean(false);
						final AdaptationTable table = this.table(item, where + ".items[" + i + "]", count, pOut, pTables);
						if (table != null && count)
						{
							this.predicate(table, item, where + ".items[" + i + "]", pOut);
						}
					}
				}
			}
		}
	}

	/** A "My tasks" block: its settings, and the workflows it keeps (a name no publication has never shows a task). */
	private void tasks(final JsonNode pBlock, final String pWhere, final List<Finding> pOut)
	{
		final String show = pBlock.path("show").asText("all");
		if (pBlock.has("show") && !"all".equals(show) && !"mine".equals(show) && !"offered".equals(show))
		{
			pOut.add(new Finding(true, pWhere + ".show", "all, mine or offered"));
		}
		final String sort = pBlock.path("sort").asText("oldest");
		if (pBlock.has("sort") && !"oldest".equals(sort) && !"newest".equals(sort))
		{
			pOut.add(new Finding(true, pWhere + ".sort", "oldest or newest"));
		}
		if (pBlock.has("max") && (!pBlock.get("max").canConvertToInt() || pBlock.get("max").asInt() < 1 || pBlock.get("max").asInt() > HomePageTasks.MAX_ROWS))
		{
			pOut.add(new Finding(true, pWhere + ".max", "a number from 1 to " + HomePageTasks.MAX_ROWS));
		}
		final JsonNode pubs = pBlock.get("pubs");
		if (pubs == null || pubs.isNull())
		{
			return;
		}
		if (!pubs.isArray())
		{
			pOut.add(new Finding(true, pWhere + ".pubs", "a list of workflow publication names (empty: every workflow)"));
			return;
		}
		Set<String> known = null;
		try
		{
			known = this.repository == null ? null : HomePageTasks.publicationNames(this.repository, this.session);
		}
		catch (final RuntimeException ex)
		{
			// not checked
		}
		for (int i = 0; i < pubs.size(); i++)
		{
			final String name = pubs.get(i).asText("").trim();
			if (name.isEmpty())
			{
				pOut.add(new Finding(true, pWhere + ".pubs[" + i + "]", "a publication name"));
			}
			else if (known != null && !known.contains(name))
			{
				pOut.add(new Finding(false, pWhere + ".pubs[" + i + "]", "no published workflow \"" + name + "\": its tasks never show"));
			}
		}
	}

	/** The settings each 1.32.0 block cannot do without, and the values its enumerations take. */
	private void required(final String pType, final JsonNode pBlock, final String pWhere, final List<Finding> pOut)
	{
		if ("due".equals(pType) && pBlock.path("field").asText("").trim().isEmpty())
		{
			pOut.add(new Finding(true, pWhere + ".field", "the date field the block watches"));
		}
		if ("chart".equals(pType))
		{
			final String by = pBlock.path("by").asText("value");
			if (!"value".equals(by) && !"month".equals(by))
			{
				pOut.add(new Finding(true, pWhere + ".by", "value or month"));
			}
			else if ("value".equals(by) && pBlock.path("field").asText("").trim().isEmpty())
			{
				pOut.add(new Finding(true, pWhere + ".field", "the field to count by (or by: month)"));
			}
		}
		if ("map".equals(pType))
		{
			for (final String k : new String[] { "lat", "lng" })
			{
				if (pBlock.path(k).asText("").trim().isEmpty())
				{
					pOut.add(new Finding(true, pWhere + "." + k, "the " + ("lat".equals(k) ? "latitude" : "longitude") + " field"));
				}
			}
		}
		if ("recent".equals(pType))
		{
			this.oneOf(pBlock, "what", pWhere, pOut, "changed", "created");
			this.oneOf(pBlock, "who", pWhere, pOut, "all", "me");
		}
		if ("launch".equals(pType))
		{
			this.oneOf(pBlock, "style", pWhere, pOut, "tiles", "buttons", "list");
		}
		if (("search".equals(pType) || "suspects".equals(pType)) && pBlock.has("explorer") && !pBlock.get("explorer").isNull() && !pBlock.get("explorer").canConvertToInt()
			&& !pBlock.get("explorer").asText("").isEmpty())
		{
			pOut.add(new Finding(true, pWhere + ".explorer", "the id of an explorer of the table (explorer_list), or none"));
		}
		if ("suspects".equals(pType))
		{
			this.suspectsExplorer(pBlock, pWhere, pOut);
		}
	}

	/**
	 * A suspects block that opens an explorer: the explorer exists, is active, is on the block's table, and holds the tile
	 * named (checked only when the server is there; the explorer's own check judges the tile itself).
	 */
	private void suspectsExplorer(final JsonNode pBlock, final String pWhere, final List<Finding> pOut)
	{
		final String tile = pBlock.path("tile").asText("").trim();
		if (!pBlock.path("explorer").canConvertToInt())
		{
			if (!tile.isEmpty())
			{
				pOut.add(new Finding(false, pWhere + ".tile", "a tile without an explorer is not used: the block opens the suspects table"));
			}
			return;
		}
		if (this.repository == null)
		{
			return;
		}
		final com.on.ebx.layout.explorer.ExplorerStore.Row r = com.on.ebx.layout.explorer.ExplorerStore.find(this.repository, pBlock.path("explorer").asInt());
		if (r == null)
		{
			pOut.add(new Finding(true, pWhere + ".explorer", "no explorer " + pBlock.path("explorer").asInt() + " (explorer_list)"));
			return;
		}
		if (!r.active)
		{
			pOut.add(new Finding(false, pWhere + ".explorer", "explorer " + r.id + " is not active: the link will show the table instead"));
		}
		final String table = pBlock.path("table").asText("");
		if (!table.isEmpty() && r.table != null && !table.equals(r.table))
		{
			pOut.add(new Finding(true, pWhere + ".explorer", "explorer " + r.id + " is on " + r.table + ", the block on " + table));
		}
		if (!tile.isEmpty() && r.json != null)
		{
			boolean found = false;
			for (final JsonNode t : HomePageBlocks.explorerTiles(r.json, java.util.Locale.ENGLISH))
			{
				found |= tile.equals(t.path("id").asText());
			}
			if (!found)
			{
				pOut.add(new Finding(true, pWhere + ".tile", "explorer " + r.id + " has no tile '" + tile + "' (explorer_get: variants[].layout.tiles[].id)"));
			}
		}
	}

	private void oneOf(final JsonNode pBlock, final String pKey, final String pWhere, final List<Finding> pOut, final String... pValues)
	{
		if (!pBlock.has(pKey))
		{
			return;
		}
		final String v = pBlock.path(pKey).asText("");
		if (!Arrays.asList(pValues).contains(v))
		{
			pOut.add(new Finding(true, pWhere + "." + pKey, String.join(", ", pValues)));
		}
	}

	/** The table a block or an item names; null (with a finding) when it cannot be found. */
	private AdaptationTable table(final JsonNode pSrc, final String pWhere, final boolean pRequired, final List<Finding> pOut, final Map<String, AdaptationTable> pTables)
	{
		final String ds = pSrc.path("ds").asText("").trim().replaceFirst("^B(?=[A-Z])", "");
		final String set = pSrc.path("dataset").asText("").trim();
		String tbl = pSrc.path("table").asText("").trim();
		if (ds.isEmpty() || set.isEmpty() || tbl.isEmpty())
		{
			if (pRequired || !ds.isEmpty())
			{
				pOut.add(new Finding(pRequired, pWhere, "ds, dataset and table are needed to read EBX data"));
			}
			return null;
		}
		if (!tbl.startsWith("/"))
		{
			tbl = "/" + tbl;
		}
		final String key = ds + "|" + set + "|" + tbl;
		if (pTables.containsKey(key))
		{
			return pTables.get(key);
		}
		AdaptationTable table = null;
		final AdaptationHome home = this.repository.lookupHome(HomeKey.forBranchName(ds));
		if (home == null || !home.isOpenBranch())
		{
			pOut.add(new Finding(true, pWhere + ".ds", "no open dataspace \"" + ds + "\""));
		}
		else
		{
			final Adaptation dataset = home.findAdaptationOrNull(AdaptationName.forName(set));
			if (dataset == null)
			{
				pOut.add(new Finding(true, pWhere + ".dataset", "no dataset \"" + set + "\" in dataspace " + ds));
			}
			else
			{
				try
				{
					table = dataset.getTable(Path.parse(tbl));
				}
				catch (final RuntimeException ex)
				{
					table = null;
				}
				if (table == null)
				{
					pOut.add(new Finding(true, pWhere + ".table", "no table \"" + tbl + "\" in dataset " + set));
				}
			}
		}
		pTables.put(key, table);
		return table;
	}

	private static String rel(final String pPath)
	{
		final String p = pPath.trim();
		return p.startsWith("./") ? p : p.startsWith("/") ? "." + p : "./" + p;
	}

	private void fields(final AdaptationTable pTable, final JsonNode pBlock, final String pWhere, final List<Finding> pOut)
	{
		final List<String[]> named = new ArrayList<String[]>();
		for (final String k : new String[] { "cols", "cfields" })
		{
			final JsonNode list = pBlock.path(k);
			for (int i = 0; i < list.size(); i++)
			{
				named.add(new String[] { k + "[" + i + "]", list.get(i).asText("") });
			}
		}
		for (final String k : new String[] { "sort", "group", "field", "lat", "lng", "sub" })
		{
			if (!pBlock.path(k).asText("").trim().isEmpty())
			{
				named.add(new String[] { k, pBlock.path(k).asText() });
			}
		}
		for (final String[] n : named)
		{
			SchemaNode node = null;
			try
			{
				node = pTable.getTableOccurrenceRootNode().getNode(Path.parse(HomePageMcp.rel(n[1])));
			}
			catch (final RuntimeException ex)
			{
				node = null;
			}
			if (node == null || !node.isTerminalValue() || node.isAssociationNode())
			{
				pOut.add(new Finding(true, pWhere + "." + n[0], "\"" + n[1] + "\" is not a field of " + pTable.getTablePath().format()));
			}
		}
	}

	/** EBX evaluates the block's filter (a predicate EBX cannot read fails here, not on the page). */
	private void predicate(final AdaptationTable pTable, final JsonNode pSrc, final String pWhere, final List<Finding> pOut)
	{
		final String pred = pSrc.path("pred").asText("").trim();
		if (pred.isEmpty())
		{
			return;
		}
		try
		{
			final Request request = pTable.createRequest();
			request.setXPathFilter(pred);
			final RequestResult result = request.execute();
			try
			{
				result.isEmpty();
			}
			finally
			{
				result.close();
			}
		}
		catch (final RuntimeException ex)
		{
			pOut.add(new Finding(true, pWhere + ".pred", "EBX cannot evaluate the filter: " + ex.getMessage()));
		}
	}

	ObjectNode validate(final JsonNode pPage)
	{
		final ObjectNode out = HomePageMcp.obj();
		LayoutMcpTools.report(out, this.check(pPage));
		return out;
	}

	// ----- writes -----------------------------------------------------------------------------------------------------

	ObjectNode put(final String pCode, final JsonNode pPage, final Integer pExpected, final String pLabel, final String pEditors, final Boolean pDefault,
		final boolean pDryRun) throws Exception
	{
		this.installed();
		if (pCode == null || !pCode.matches(HomePageStore.CODE_PATTERN))
		{
			throw new Refusal("INVALID_CODE", "code: 1 to 80 letters, digits, - _ . (\"" + pCode + "\")");
		}
		final ObjectNode out = HomePageMcp.obj();
		out.put("code", pCode);
		final List<Finding> findings = this.check(pPage);
		LayoutMcpTools.report(out, findings);
		final Adaptation existing = HomePageStore.find(this.repository, pCode);
		final int stored = HomePageMcp.version(existing);
		out.put("storedVersion", stored);
		out.put("created", existing == null);
		if (LayoutMcpTools.hasError(findings))
		{
			return LayoutMcpTools.refused(out, "INVALID", "Not saved: the page has errors (errors[]).");
		}
		if (pExpected != null && stored != pExpected.intValue())
		{
			return LayoutMcpTools.refused(out, "VERSION_CONFLICT", "Not saved: version " + stored + " is stored, not " + pExpected
				+ ". Read it again (homepage_get) and merge.");
		}
		if (pDryRun)
		{
			out.put("saved", false);
			out.put("dryRun", true);
			return out;
		}
		final String label = pLabel != null && !pLabel.trim().isEmpty() ? pLabel.trim() : existing == null ? pCode : null;
		final Boolean isDefault = pDefault != null ? pDefault : existing == null ? Boolean.valueOf(HomePageStore.all(this.repository).isEmpty()) : null;
		final int version = HomePageStore.save(this.repository, this.session, pCode, label, LayoutStore.json().writeValueAsString(pPage), pEditors, isDefault);
		out.put("saved", true);
		out.put("version", version);
		out.put("url", this.url(pCode));
		return out;
	}

	/** The pages an announcement call acts on: one code, or "*" for every page. */
	private List<Adaptation> targets(final String pCode) throws Refusal
	{
		this.installed();
		final List<Adaptation> out = new ArrayList<Adaptation>();
		if ("*".equals(pCode))
		{
			out.addAll(HomePageStore.all(this.repository));
			if (out.isEmpty())
			{
				throw new Refusal("NOT_FOUND", "There is no home page yet: create one (homepage_put) first.");
			}
			return out;
		}
		final Adaptation row = HomePageStore.find(this.repository, pCode);
		if (row == null)
		{
			throw new Refusal("NOT_FOUND", "No home page \"" + pCode + "\" (homepage_list gives the codes; \"*\" means every page).");
		}
		out.add(row);
		return out;
	}

	/** An announcement as given, completed: id, level, dismiss, and plain texts as one text per locale of the instance. */
	ObjectNode complete(final JsonNode pAnn) throws Refusal
	{
		if (pAnn == null || !pAnn.isObject())
		{
			throw new Refusal("MISSING_ARGUMENT", "announcement must be an object {id?, level, head, text, from, until, roles?, dismiss?}.");
		}
		final ObjectNode a = (ObjectNode) pAnn.deepCopy();
		if (a.path("id").asText("").trim().isEmpty())
		{
			a.put("id", "a" + Long.toString(System.currentTimeMillis(), 36));
		}
		if (!a.has("level") || a.get("level").isNull())
		{
			a.put("level", "info");
		}
		if (!a.has("dismiss") || a.get("dismiss").isNull())
		{
			a.put("dismiss", true);
		}
		if (a.path("roles").isArray())
		{
			final ArrayNode roles = LayoutStore.json().createArrayNode();
			for (final JsonNode r : a.get("roles"))
			{
				roles.add(this.plainRole(r.asText("")));
			}
			a.set("roles", roles);
		}
		final List<String> locales = new ArrayList<String>();
		for (final Locale l : this.repository == null ? Collections.<Locale> emptyList() : this.repository.getLocales())
		{
			locales.add(l.toLanguageTag());
		}
		for (final String k : new String[] { "head", "text" })
		{
			if (a.has(k))
			{
				a.set(k, HomePageAnnouncements.localized(a.get(k), locales));
			}
		}
		return a;
	}

	ObjectNode announce(final String pCode, final JsonNode pAnn, final Integer pExpected, final boolean pDryRun) throws Exception
	{
		final ObjectNode ann = this.complete(pAnn);
		final List<Adaptation> rows = this.targets(pCode);
		if (pExpected != null && rows.size() == 1 && HomePageMcp.version(rows.get(0)) != pExpected.intValue())
		{
			final ObjectNode out = HomePageMcp.obj();
			out.put("storedVersion", HomePageMcp.version(rows.get(0)));
			return LayoutMcpTools.refused(out, "VERSION_CONFLICT", "Not saved: version " + HomePageMcp.version(rows.get(0)) + " is stored, not " + pExpected + ".");
		}
		final ObjectNode out = HomePageMcp.obj();
		out.set("announcement", ann);
		out.put("state", HomePageAnnouncements.state(ann, System.currentTimeMillis(), TimeZone.getDefault()));
		out.put("timeZone", TimeZone.getDefault().getID());
		final ArrayNode pages = out.putArray("pages");
		// every page checked first: nothing is written when one of them would be refused
		final List<ObjectNode> bodies = new ArrayList<ObjectNode>();
		final List<Boolean> replaced = new ArrayList<Boolean>();
		for (final Adaptation row : rows)
		{
			final JsonNode parsed = HomePageMcp.parse(row.getString(HomePageStore.PAGE));
			final ObjectNode body = parsed instanceof ObjectNode ? (ObjectNode) parsed : HomePageMcp.obj();
			replaced.add(Boolean.valueOf(HomePageAnnouncements.upsert(body, ann.deepCopy())));
			final List<String> problems = HomePageAnnouncements.problems(body.get(HomePageAnnouncements.KEY), TimeZone.getDefault());
			if (!problems.isEmpty())
			{
				final ArrayNode errors = out.putArray("errors");
				for (final String p : problems)
				{
					errors.addObject().put("where", row.getString(HomePageStore.CODE)).put("text", p);
				}
				return LayoutMcpTools.refused(out, "INVALID", "Not saved: the announcement is not valid (errors[]).");
			}
			bodies.add(body);
		}
		final ArrayNode warnings = out.putArray("warnings");
		for (final String w : HomePageAnnouncements.warnings(LayoutStore.json().createArrayNode().add(ann), System.currentTimeMillis(), TimeZone.getDefault()))
		{
			warnings.addObject().put("where", "announcement").put("text", w.replaceFirst("^announcements\\[0\\]: ", ""));
		}
		for (final String k : HomePageAnnouncements.unknownKeys(ann))
		{
			warnings.addObject().put("where", "announcement." + k).put("text", "unknown setting, ignored");
		}
		final List<Finding> roleFindings = new ArrayList<Finding>();
		this.checkRoles(ann.get("roles"), "announcement.roles", roleFindings);
		for (final Finding f : roleFindings)
		{
			warnings.addObject().put("where", f.where).put("text", f.text);
		}
		for (int i = 0; i < rows.size(); i++)
		{
			final String code = rows.get(i).getString(HomePageStore.CODE);
			final ObjectNode p = pages.addObject().put("code", code).put("replaced", replaced.get(i).booleanValue());
			if (pDryRun)
			{
				p.put("saved", false);
				continue;
			}
			p.put("version", HomePageStore.save(this.repository, this.session, code, null, LayoutStore.json().writeValueAsString(bodies.get(i)), null, null));
			p.put("saved", true);
			p.put("url", this.url(code));
		}
		out.put("dryRun", pDryRun);
		return out;
	}

	ObjectNode unannounce(final String pCode, final String pId, final boolean pDryRun) throws Exception
	{
		if (pId == null || pId.trim().isEmpty())
		{
			throw new Refusal("MISSING_ARGUMENT", "id is required (homepage_get or homepage_list give the announcements' ids).");
		}
		final ObjectNode out = HomePageMcp.obj();
		final ArrayNode pages = out.putArray("pages");
		int removed = 0;
		for (final Adaptation row : this.targets(pCode))
		{
			final JsonNode parsed = HomePageMcp.parse(row.getString(HomePageStore.PAGE));
			final String code = row.getString(HomePageStore.CODE);
			if (!(parsed instanceof ObjectNode) || !HomePageAnnouncements.remove((ObjectNode) parsed, pId.trim()))
			{
				continue;
			}
			removed++;
			final ObjectNode p = pages.addObject().put("code", code);
			if (!pDryRun)
			{
				p.put("version", HomePageStore.save(this.repository, this.session, code, null, LayoutStore.json().writeValueAsString(parsed), null, null));
			}
			p.put("saved", !pDryRun);
		}
		out.put("removed", removed);
		if (removed == 0)
		{
			out.put("code", "NOT_FOUND");
			out.put("error", "No announcement \"" + pId + "\" on " + ("*".equals(pCode) ? "any page" : "page " + pCode) + ".");
		}
		out.put("dryRun", pDryRun);
		return out;
	}
}
