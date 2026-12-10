package com.on.ebx.layout.explorer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 1.37.0: what the explorer's Actions menu holds, before the EBX permissions are asked (the page then keeps only the
 * entries EBX lets the user run on the table). Pure: no EBX call, run offline by {@code ExplorerTest}.
 *
 * <p>With {@code header.autoActions}, the menu is filled like a table view's: EBX's own table services that a web
 * component can open, then the services of the modules that EBX knows (the list a perspective action offers), then the
 * entries written by hand ({@code header.actions}). An entry written by hand for a service the automatic part already
 * holds takes its place (its label, roles and {@code filtered} win). {@code autoActions.exclude} leaves keys out.
 */
public final class TableActions
{
	/** EBX's own table services a web component can open, in the order of a table view's menu: key, filtered by default, group. */
	static final String[][] BUILT_INS = {
		{ "@exportToCSV", "true", "io" }, { "@exportToXML", "true", "io" }, { "@importFromCSV", "false", "io" }, { "@importFromXML", "false", "io" },
		{ "@validation", "false", "check" } };
	/**
	 * Built-in services whose Javadoc says they "cannot be called directly from UIHttpManagerComponent": an entry for them
	 * shows nothing usable. A selection is deleted by the explorer itself (its delete request, under the user's session).
	 */
	public static final Set<String> NOT_FROM_WEB_COMPONENT = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList("@massdelete", "@massUpdate", "@viewHistory")));
	/** Module services the automatic menu never offers: the explorer itself and the pages that do not act on this table. */
	static final Set<String> NEVER = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList("ebx-layout-designer@Explorer", "ebx-layout-designer@HomePage",
		"ebx-layout-designer@LayoutsHome", "ebx-layout-designer@About")));

	/** One entry of the menu, still to be checked against the user's permissions. */
	public static final class Entry
	{
		/** The service key as written ({@code @exportToCSV}, {@code module@Service}). */
		public final String key;
		/** A label written by hand (a text or one per locale); null = the module's label, or the page's word for a built-in. */
		public final JsonNode label;
		/** The module's own label in the user's locale (automatic module entries); null otherwise. */
		public final String moduleLabel;
		/** On the table as the page filters it (or on the records ticked). */
		public final boolean filtered;
		/** "io", "check", "module" or "own": the page draws a separator between groups. */
		public final String group;
		/** Roles written by hand; null = no role condition. */
		public final JsonNode roles;
		/** A built-in service: the page names it in the user's language. */
		public final boolean builtIn;

		Entry(final String pKey, final JsonNode pLabel, final String pModuleLabel, final boolean pFiltered, final String pGroup, final JsonNode pRoles, final boolean pBuiltIn)
		{
			this.key = pKey;
			this.label = pLabel;
			this.moduleLabel = pModuleLabel;
			this.filtered = pFiltered;
			this.group = pGroup;
			this.roles = pRoles;
			this.builtIn = pBuiltIn;
		}
	}

	private TableActions()
	{
	}

	/** {@code true}, or an object (its {@code exclude} list): the menu is filled automatically. */
	public static boolean auto(final JsonNode pHeader)
	{
		final JsonNode a = pHeader == null ? null : pHeader.get("autoActions");
		return a != null && (a.isBoolean() ? a.asBoolean() : a.isObject());
	}

	/** {@code header.selection}: {@code true}, or an object; the cards get a box to tick and the menu acts on the ticked records. */
	public static boolean selection(final JsonNode pHeader)
	{
		final JsonNode s = pHeader == null ? null : pHeader.get("selection");
		return s != null && (s.isBoolean() ? s.asBoolean() : s.isObject());
	}

	/** The keys a selection action may not offer ({@code selection.exclude}: {@code delete}, {@code duplicate}, {@code compare}, {@code open}). */
	public static Set<String> selectionExcluded(final JsonNode pHeader)
	{
		final JsonNode s = pHeader == null ? null : pHeader.get("selection");
		return s != null && s.isObject() ? TableActions.strings(s.get("exclude")) : Collections.<String>emptySet();
	}

	/** At most this many records ticked at once (the page refuses more); {@code selection.max}, 1 to 1,000, default 500. */
	public static int selectionMax(final JsonNode pHeader)
	{
		final JsonNode s = pHeader == null ? null : pHeader.get("selection");
		final int max = s != null && s.isObject() && s.path("max").canConvertToInt() ? s.path("max").asInt() : 500;
		return Math.max(1, Math.min(1000, max));
	}

	/**
	 * The entries of the menu, automatic ones first. {@code pModuleServices}: key and label of every module service EBX
	 * knows (any order; the result sorts them by label); ignored without {@code autoActions}.
	 */
	public static List<Entry> plan(final JsonNode pHeader, final List<String[]> pModuleServices)
	{
		return TableActions.plan(pHeader, pModuleServices, null);
	}

	/**
	 * As {@link #plan(JsonNode, List)}, for a table whose data model is {@code pModel} (its schema location,
	 * {@code urn:ebx:module:<module>:<path>} or {@code urn:ebx:publication:<name>}): a service declared in ANOTHER data model
	 * ({@code module@/WEB-INF/…/X.xsd@Service}) is left out. EBX cannot run it on this table, and asking its permission
	 * there logs a WARN and an ERROR ("No service with key … could be found") at each display (seen on 6.3.0-gp).
	 */
	public static List<Entry> plan(final JsonNode pHeader, final List<String[]> pModuleServices, final String pModel)
	{
		final Map<String, Entry> out = new LinkedHashMap<String, Entry>();
		if (TableActions.auto(pHeader))
		{
			final JsonNode a = pHeader.get("autoActions");
			final Set<String> exclude = a.isObject() ? TableActions.strings(a.get("exclude")) : Collections.<String>emptySet();
			for (final String[] b : TableActions.BUILT_INS)
			{
				if (!exclude.contains(b[0]))
				{
					out.put(b[0], new Entry(b[0], null, null, Boolean.parseBoolean(b[1]), b[2], null, true));
				}
			}
			final List<String[]> modules = new ArrayList<String[]>();
			for (final String[] m : pModuleServices == null ? Collections.<String[]>emptyList() : pModuleServices)
			{
				final String key = m[0] == null ? "" : m[0].trim();
				// EBX's own services come from the list above: the catalogue writes them ebx-root-1.0@…, a key EBX refuses on a table
				if (key.isEmpty() || key.startsWith("ebx-root-1.0@") || key.startsWith("@") || TableActions.NEVER.contains(key) || exclude.contains(key)
					|| !TableActions.ofModel(key, pModel))
				{
					continue;
				}
				modules.add(new String[] { key, TableActions.moduleLabel(m.length > 1 ? m[1] : null, key) });
			}
			modules.sort((x, y) -> x[1].compareToIgnoreCase(y[1]));
			for (final String[] m : modules)
			{
				if (!out.containsKey(m[0]))
				{
					// a module's service opens on the table, as from a perspective action: what it does with a filter is unknown
					out.put(m[0], new Entry(m[0], null, m[1], false, "module", null, false));
				}
			}
		}
		for (final JsonNode a : pHeader == null ? Collections.<JsonNode>emptyList() : TableActions.list(pHeader.get("actions")))
		{
			final String key = a.path("service").asText("").trim();
			if (key.isEmpty() || !TableActions.ofModel(key, pModel))
			{
				continue;
			}
			final Entry auto = out.get(key);
			final JsonNode label = a.hasNonNull("label") ? a.get("label") : null;
			final boolean filtered = !a.path("filtered").isBoolean() || a.path("filtered").asBoolean();
			final Entry own = new Entry(key, label, auto == null ? null : auto.moduleLabel, filtered, auto == null ? "own" : auto.group, a.get("roles"),
				auto != null && auto.builtIn && label == null);
			// written by hand for a service the automatic part holds: it takes that place
			out.put(key, own);
		}
		return new ArrayList<Entry>(out.values());
	}

	/**
	 * 1.37.1: the entries written by hand only ({@code header.actions}). With {@code autoActions}, everything EBX can list
	 * for the table is in EBX's own Actions menu at the top of the explorer ({@link #toolbar}); the page's own menu keeps
	 * the records ticked and what the explorer's author added.
	 */
	public static List<Entry> handWritten(final JsonNode pHeader, final String pModel)
	{
		if (!(pHeader instanceof com.fasterxml.jackson.databind.node.ObjectNode))
		{
			return TableActions.plan(pHeader, Collections.<String[]>emptyList(), pModel);
		}
		final com.fasterxml.jackson.databind.node.ObjectNode copy = ((com.fasterxml.jackson.databind.node.ObjectNode) pHeader).deepCopy();
		copy.remove("autoActions");
		return TableActions.plan(copy, Collections.<String[]>emptyList(), pModel);
	}

	/** 1.37.1: the service groups our modules register: EBX draws each as its own sub-menu, with its own label. */
	static final Map<String, String> KNOWN_GROUPS;
	static
	{
		final Map<String, String> g = new LinkedHashMap<String, String>();
		g.put("ebx-layout-designer", "LayoutDesigner");
		g.put("ebx-connectors", "Connectors");
		g.put("ebx-data-catalog", "Catalog");
		g.put("ebx-mdm-factory", "MdmFactory");
		g.put("ebx-agents", "Agents");
		g.put("ebx-pim", "Pim");
		g.put("ebx-privacy", "Privacy");
		g.put("ebx-tiers", "Tiers");
		KNOWN_GROUPS = Collections.unmodifiableMap(g);
	}

	/** What EBX's own Actions menu holds, besides its built-in groups: module services by module, and the keys to leave out. */
	public static final class Toolbar
	{
		/** Services the author left out ({@code autoActions.exclude}) and the explorer's own pages: never in the menu. */
		public final Set<String> excluded = new java.util.LinkedHashSet<String>();
		/** Modules whose service group EBX draws itself: module name → group name. */
		public final Map<String, String> groups = new LinkedHashMap<String, String>();
		/** Other modules: a readable name → [key, label] of each service, drawn as a sub-menu of that name. */
		public final Map<String, List<String[]>> subMenus = new java.util.TreeMap<String, List<String[]>>(String.CASE_INSENSITIVE_ORDER);
		/** Every module service listed here, kept out of EBX's "services without group" so that none shows twice. */
		public final Set<String> listed = new java.util.LinkedHashSet<String>();
	}

	public static Toolbar toolbar(final JsonNode pHeader, final List<String[]> pModuleServices, final String pModel)
	{
		final Toolbar out = new Toolbar();
		final JsonNode a = pHeader == null ? null : pHeader.get("autoActions");
		out.excluded.addAll(a != null && a.isObject() ? TableActions.strings(a.get("exclude")) : Collections.<String>emptySet());
		out.excluded.addAll(TableActions.NEVER);
		for (final String[] m : pModuleServices == null ? Collections.<String[]>emptyList() : pModuleServices)
		{
			final String key = m[0] == null ? "" : m[0].trim();
			final int at = key.indexOf('@');
			if (at <= 0 || key.startsWith("ebx-root-1.0@") || !TableActions.ofModel(key, pModel))
			{
				continue;
			}
			final String module = key.substring(0, at);
			// an add-on's services without group: EBX draws them itself, in a sub-menu with the add-on's label (Match and
			// Merge, Data Exchange, Insight…), through the "services without group" (listing them here too would show them twice)
			if (module.startsWith("ebx-addon-"))
			{
				continue;
			}
			if (TableActions.KNOWN_GROUPS.containsKey(module))
			{
				out.groups.put(module, TableActions.KNOWN_GROUPS.get(module));
				continue;
			}
			out.listed.add(key);
			if (!out.excluded.contains(key))
			{
				out.subMenus.computeIfAbsent(TableActions.readable(module), x -> new ArrayList<String[]>())
					.add(new String[] { key, TableActions.moduleLabel(m.length > 1 ? m[1] : null, key) });
			}
		}
		return out;
	}

	/** A CSV cell for Excel in Europe (semicolon), quoted when it must be; a formula sign is neutralised. */
	public static String csvCell(final String pValue)
	{
		String v = pValue == null ? "" : pValue;
		if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0)
		{
			v = "'" + v;
		}
		return v.indexOf(';') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0 ? '"' + v.replace("\"", "\"\"") + '"' : v;
	}

	/** A module's name as a person reads it: {@code ebx-addon-foo-bar} → "Foo Bar". */
	static String readable(final String pModule)
	{
		final String m = pModule.replaceFirst("^ebx-addon-", "").replaceFirst("^ebx-", "");
		final StringBuilder b = new StringBuilder();
		for (final String w : m.split("[-_.]+"))
		{
			if (!w.isEmpty())
			{
				b.append(b.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
			}
		}
		return b.length() == 0 ? pModule : b.toString();
	}

	/**
	 * False for a service declared in a data model other than {@code pModel} ({@code module@/path/X.xsd@Service} names its
	 * model: {@code urn:ebx:module:module:/path/X.xsd}); true for any other key, and when the model is not known.
	 */
	public static boolean ofModel(final String pKey, final String pModel)
	{
		final int first = pKey == null ? -1 : pKey.indexOf('@');
		final int last = pKey == null ? -1 : pKey.lastIndexOf('@');
		if (pModel == null || first < 0 || last <= first || pKey.charAt(first + 1) != '/')
		{
			return true;
		}
		return pModel.equals("urn:ebx:module:" + pKey.substring(0, first) + ":" + pKey.substring(first + 1, last));
	}

	/**
	 * 1.37.2: services EBX lets the explorer open on the records ticked, as a filter of the table: those of this list were
	 * seen exporting the filtered records only (Data Exchange's Excel export, the new and the earlier add-on; 6.3 GA).
	 * EBX's own exports ({@code @exportToCSV}, {@code @exportToXML}) take the whole table and are not offered.
	 */
	public static final List<String> ON_TICKED = java.util.Collections.unmodifiableList(java.util.Arrays.asList(
		"ebx-addon-dint@ExportExcelSingleTable", "ebx-addon-dint@ExportCSVSingleTable", "ebx-addon-adix@ExportExcel"));

	/**
	 * 1.37.3: Match and Merge services that work on ONE record opened as a filter of the table (6.3 GA): offered on the
	 * records ticked when exactly one is ticked. They are not in the catalogue of services offered to perspectives: present
	 * when the add-on is (any of its services in the catalogue). Their label comes from this module's bundles.
	 */
	public static final List<String> ON_ONE_TICKED = java.util.Collections.unmodifiableList(java.util.Arrays.asList(
		"ebx-addon-mame@MetaData", "ebx-addon-mame@ManageGroup", "ebx-addon-mame@LineageView"));

	/**
	 * 1.37.3: services EBX lists in the explorer's Actions menu that a table view's own Actions menu does not show (6.3 GA,
	 * compared on two matched tables): Match and Merge's legacy services, its merge (it needs records selected in a table
	 * view: never from the explorer) and Data Exchange's earlier services without "OnUI" (each beside its "OnUI" twin).
	 */
	public static final List<String> NOT_IN_TABLE_VIEW = java.util.Collections.unmodifiableList(java.util.Arrays.asList(
		"ebx-addon-mame@LegacyChangeState", "ebx-addon-mame@LegacyRunMatch", "ebx-addon-mame@LegacyValidationMatchingTable",
		"ebx-addon-mame@LegacyCleansing", "ebx-addon-mame@LegacyMetadataValidation", "ebx-addon-mame@LegacyMerge",
		"ebx-addon-mame@ValidationConsolidatedView", "ebx-addon-mame@Merge",
		"ebx-addon-adix@ExportExcel", "ebx-addon-adix@ExportXML", "ebx-addon-adix@ImportSingleExcel"));

	/** Key, label (null: from this module's bundles) and "one" or "any" for the services offered on the records ticked. */
	public static List<String[]> onTicked(final JsonNode pHeader, final List<String[]> pModuleServices)
	{
		final List<String[]> out = new ArrayList<String[]>();
		if (!TableActions.selection(pHeader))
		{
			return out;
		}
		final Set<String> excluded = TableActions.selectionExcluded(pHeader);
		for (final String key : TableActions.ON_TICKED)
		{
			if (excluded.contains(key))
			{
				continue;
			}
			for (final String[] svc : pModuleServices)
			{
				if (key.equals(svc[0]))
				{
					out.add(new String[] {key, TableActions.moduleLabel(svc[1], key), "any"});
					break;
				}
			}
		}
		for (final String key : TableActions.ON_ONE_TICKED)
		{
			final String module = key.substring(0, key.indexOf('@') + 1);
			if (excluded.contains(key))
			{
				continue;
			}
			for (final String[] svc : pModuleServices)
			{
				if (svc[0].startsWith(module))
				{
					out.add(new String[] {key, null, "one"});
					break;
				}
			}
		}
		return out;
	}

	/** A module service's label without the "[module - model] " the catalogue puts before it. */
	static String moduleLabel(final String pLabel, final String pKey)
	{
		String l = pLabel == null ? "" : pLabel.trim();
		if (l.startsWith("["))
		{
			final int end = l.indexOf(']');
			if (end > 0)
			{
				l = l.substring(end + 1).trim();
			}
		}
		return l.isEmpty() ? pKey : l;
	}

	private static Set<String> strings(final JsonNode pList)
	{
		final Set<String> s = new HashSet<String>();
		for (final JsonNode x : TableActions.list(pList))
		{
			if (x.isTextual() && !x.asText().trim().isEmpty())
			{
				s.add(x.asText().trim());
			}
		}
		return s;
	}

	private static List<JsonNode> list(final JsonNode pList)
	{
		final List<JsonNode> l = new ArrayList<JsonNode>();
		if (pList != null && pList.isArray())
		{
			for (final JsonNode x : pList)
			{
				l.add(x);
			}
		}
		return l;
	}
}
