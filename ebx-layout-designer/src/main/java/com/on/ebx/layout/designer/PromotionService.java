package com.on.ebx.layout.designer;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.LayoutPaths;
import com.on.ebx.layout.runtime.LayoutStore;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureContext;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.Profile;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.ValueContextForUpdate;

/**
 * The operations of the promotion provider ({@link PromotionProvider}) on this instance: reads the rows of
 * {@code /root/FormLayout}, {@code /root/ExplorerLayout} and {@code /root/HomePage} of the module's dataset, and writes them
 * in one procedure at import. Administrators only, like the designer pages and the MCP tools; the dataset is hidden to every
 * profile ({@code osd:access="--"}), so writes run with all privileges after that check, as every save of the designer does.
 * Never touched: {@code UserFormPreference}, {@code ExplorerFavorite}, {@code UserHomePage}, {@code HomePageRead}.
 */
final class PromotionService
{
	private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

	private final Session session;
	private final Repository repository;
	private final Locale locale;

	PromotionService(final Session pSession, final Repository pRepository)
	{
		this.session = pSession;
		this.repository = pRepository;
		this.locale = pSession.getLocale() == null ? Locale.ENGLISH : pSession.getLocale();
	}

	JsonNode call(final String pMethod, final JsonNode pParams) throws PromotionPlan.Refusal
	{
		if ("describe".equals(pMethod))
		{
			return this.describe();
		}
		if (!this.session.isUserInRole(Profile.ADMINISTRATOR))
		{
			throw new PromotionPlan.Refusal("FORBIDDEN", "Moving the Layout Designer's forms, explorers and home pages is for administrators: sign in as an administrator.");
		}
		final Adaptation dataset = LayoutStore.dataset(this.repository);
		if (dataset == null)
		{
			throw new PromotionPlan.Refusal("UNAVAILABLE", "The dataset " + LayoutPaths.DATASPACE + "/" + LayoutPaths.DATASET
				+ " does not exist on this instance: install the Layout Designer module (it creates the dataset at its first start).");
		}
		switch (pMethod)
		{
			case "inventory":
				return this.inventory(new Snapshot(this.repository, dataset));
			case "export":
				return this.export(new Snapshot(this.repository, dataset), pParams);
			case "check":
				return PromotionPlan.plan(pParams.get("section"), pParams.get("options"), new Snapshot(this.repository, dataset)).toJson();
			case "import":
				return this.importSection(dataset, pParams);
			default:
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "Unknown method '" + pMethod + "'.");
		}
	}

	// ---------------------------------------------------------------- describe, inventory, export

	private ObjectNode describe()
	{
		final ObjectNode out = PromotionService.NODES.objectNode();
		out.put("module", PromotionPlan.MODULE);
		out.put("label", Messages.get(this.locale, "promotion.label"));
		out.put("version", ModuleVersion.version());
		out.put("contract", PromotionPlan.CONTRACT);
		final ArrayNode kinds = out.putArray("kinds");
		for (final String kind : PromotionPlan.KINDS)
		{
			final ObjectNode k = kinds.addObject();
			k.put("kind", kind);
			k.put("label", Messages.get(this.locale, "promotion.kind." + kind));
			k.put("plural", Messages.get(this.locale, "promotion.kinds." + kind));
		}
		return out;
	}

	private ObjectNode inventory(final Snapshot pSnapshot)
	{
		final ObjectNode out = PromotionService.NODES.objectNode();
		final ArrayNode items = out.putArray("items");
		for (final FormRow r : pSnapshot.forms)
		{
			final ObjectNode item = PromotionService.item(items, PromotionPlan.FORM, r.key, r.label == null || r.label.trim().isEmpty() ? r.table : r.label);
			item.put("group", r.model);
			String detail = r.table + " · " + Messages.get(this.locale, r.active ? "promotion.active" : "promotion.inactive");
			if (r.notShown)
			{
				detail += " · " + Messages.get(this.locale, "promotion.formNotShown");
			}
			if (pSnapshot.formKeyCount(r.key) > 1)
			{
				detail += " · " + Messages.get(this.locale, "promotion.sameKey");
			}
			item.put("detail", detail);
		}
		for (final ExplorerRow r : pSnapshot.explorers)
		{
			final ObjectNode item = PromotionService.item(items, PromotionPlan.EXPLORER, r.key, r.label == null || r.label.trim().isEmpty() ? r.table : r.label);
			item.put("group", r.model);
			String detail = r.table + " · " + Messages.get(this.locale, r.active ? "promotion.active" : "promotion.inactive");
			if (pSnapshot.explorersWithKey(r.key).size() > 1)
			{
				detail += " · " + Messages.get(this.locale, "promotion.sameKey");
			}
			item.put("detail", detail);
		}
		for (final PageRow r : pSnapshot.pages)
		{
			final ObjectNode item = PromotionService.item(items, PromotionPlan.HOME_PAGE, r.code, r.label == null || r.label.trim().isEmpty() ? r.code : r.label);
			item.put("group", Messages.get(this.locale, "promotion.kinds." + PromotionPlan.HOME_PAGE));
			item.put("detail", r.code + (r.isDefault ? " · " + Messages.get(this.locale, "promotion.defaultPage") : ""));
			final Set<String> keys = new LinkedHashSet<String>();
			pSnapshot.pageData(r, keys, null);
			PromotionService.dependsOn(item, keys);
		}
		return out;
	}

	private ObjectNode export(final Snapshot pSnapshot, final JsonNode pParams) throws PromotionPlan.Refusal
	{
		final JsonNode wanted = pParams.get("items");
		if (wanted == null || !wanted.isArray())
		{
			throw new PromotionPlan.Refusal("INVALID_REQUEST", "params.items must be a list of {\"kind\", \"key\"} (see inventory).");
		}
		final ObjectNode out = PromotionService.NODES.objectNode();
		final ObjectNode section = out.putObject("section");
		section.put("module", PromotionPlan.MODULE);
		section.put("version", ModuleVersion.version());
		section.put("contract", PromotionPlan.CONTRACT);
		final ArrayNode items = section.putArray("items");
		final ArrayNode missing = out.putArray("missing");
		out.putArray("secrets");
		final ArrayNode warnings = out.putArray("warnings");
		final Set<String> done = new java.util.HashSet<String>();
		for (final JsonNode w : wanted)
		{
			final String kind = w.path("kind").asText("");
			final String key = w.path("key").asText("");
			if (!PromotionPlan.KINDS.contains(kind))
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "Unknown kind '" + kind + "': this module offers " + PromotionPlan.KINDS + ".");
			}
			if (!done.add(kind + " " + key))
			{
				continue;
			}
			final JsonNode data;
			String label;
			final Set<String> deps = new LinkedHashSet<String>();
			if (PromotionPlan.FORM.equals(kind))
			{
				final List<FormRow> rows = pSnapshot.formsWithKey(key);
				if (rows.isEmpty())
				{
					missing.add(kind + " " + key);
					continue;
				}
				if (rows.size() > 1)
				{
					throw PromotionService.sameKey(kind, key);
				}
				data = Snapshot.formData(rows.get(0));
				label = rows.get(0).label == null || rows.get(0).label.trim().isEmpty() ? rows.get(0).table : rows.get(0).label;
			}
			else if (PromotionPlan.EXPLORER.equals(kind))
			{
				final List<ExplorerRow> rows = pSnapshot.explorersWithKey(key);
				if (rows.isEmpty())
				{
					missing.add(kind + " " + key);
					continue;
				}
				if (rows.size() > 1)
				{
					throw PromotionService.sameKey(kind, key);
				}
				data = Snapshot.explorerData(rows.get(0));
				label = rows.get(0).label == null || rows.get(0).label.trim().isEmpty() ? rows.get(0).table : rows.get(0).label;
			}
			else
			{
				final PageRow row = pSnapshot.page(key);
				if (row == null)
				{
					missing.add(kind + " " + key);
					continue;
				}
				final List<Integer> unknown = new ArrayList<Integer>();
				data = pSnapshot.pageData(row, deps, unknown);
				label = row.label == null || row.label.trim().isEmpty() ? row.code : row.label;
				for (final Integer id : new LinkedHashSet<Integer>(unknown))
				{
					warnings.add("Home page " + key + ": a block opens the explorer " + id + ", which does not exist here: exported without it (the block opens its table).");
				}
				for (final String dep : deps)
				{
					if (pSnapshot.explorersWithKey(dep).size() > 1)
					{
						warnings.add("Home page " + key + ": the explorer it opens, '" + dep + "', has the same key as another explorer here: rename one so that the target finds it.");
					}
				}
			}
			final ObjectNode item = PromotionService.item(items, kind, key, label);
			item.put("hash", PromotionPlan.hash(data));
			PromotionService.dependsOn(item, deps);
			if (!item.has("dependsOn"))
			{
				item.putArray("dependsOn");
			}
			item.set("data", data);
		}
		return out;
	}

	private static PromotionPlan.Refusal sameKey(final String pKind, final String pKey)
	{
		return new PromotionPlan.Refusal("INVALID_REQUEST", "Two " + pKind + "s of this instance have the key '" + pKey
			+ "': rename one in the designer (the label is part of the key), then export again.");
	}

	private static ObjectNode item(final ArrayNode pItems, final String pKind, final String pKey, final String pLabel)
	{
		final ObjectNode item = pItems.addObject();
		item.put("kind", pKind);
		item.put("key", pKey);
		item.put("label", pLabel);
		return item;
	}

	private static void dependsOn(final ObjectNode pItem, final Set<String> pExplorerKeys)
	{
		if (pExplorerKeys.isEmpty())
		{
			return;
		}
		final ArrayNode deps = pItem.putArray("dependsOn");
		for (final String key : pExplorerKeys)
		{
			final ObjectNode d = deps.addObject();
			d.put("module", PromotionPlan.MODULE);
			d.put("kind", PromotionPlan.EXPLORER);
			d.put("key", key);
		}
	}

	// ---------------------------------------------------------------- import

	private JsonNode importSection(final Adaptation pDataset, final JsonNode pParams) throws PromotionPlan.Refusal
	{
		final JsonNode section = pParams.get("section");
		final JsonNode options = pParams.get("options");
		// the request is judged before any procedure: a refusal never becomes a rolled-back procedure (EBX logs those as errors)
		final PromotionPlan.Plan first = PromotionPlan.plan(section, options, new Snapshot(this.repository, pDataset));
		if (!first.writesAnything())
		{
			return first.toJson();
		}
		final PromotionPlan.Plan[] done = { first };
		final List<Integer> written = new ArrayList<Integer>();
		final String user = this.session.getUserReference() == null ? "" : this.session.getUserReference().getUserId();
		final ProcedureResult result = ProgrammaticService.createForSession(this.session, pDataset.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				// planned again inside the procedure: what is written is what is read in the same transaction
				final Snapshot snapshot = new Snapshot(PromotionService.this.repository, pDataset);
				final PromotionPlan.Plan plan = PromotionPlan.plan(section, options, snapshot);
				done[0] = plan;
				if (plan.writesAnything())
				{
					PromotionService.write(pContext, snapshot, plan, user, written);
				}
			}
		});
		if (result.hasFailed())
		{
			final ObjectNode out = first.toJson();
			out.put("error", "Nothing was written: " + result.getExceptionFullMessage(Locale.ENGLISH));
			return out;
		}
		for (final Integer id : written)
		{
			com.on.ebx.layout.explorer.Views.forget(id.intValue());
		}
		int created = 0, updated = 0;
		for (final PromotionPlan.Decision d : done[0].decisions)
		{
			created += PromotionPlan.CREATED.equals(d.action) ? 1 : 0;
			updated += PromotionPlan.UPDATED.equals(d.action) ? 1 : 0;
		}
		LoggingCategory.getKernel().info("[layout-designer] promotion import by " + user + ": " + created + " created, " + updated + " updated.");
		return done[0].toJson();
	}

	/** Writes forms and explorers, then the home pages (their references resolved to the explorers' ids, new ones included). */
	static void write(final ProcedureContext pContext, final Snapshot pSnapshot, final PromotionPlan.Plan pPlan, final String pUser, final List<Integer> pExplorers)
		throws Exception
	{
		final Date now = new Date();
		final Map<String, Integer> createdExplorers = new HashMap<String, Integer>();
		for (final PromotionPlan.Decision d : pPlan.decisions)
		{
			if (!d.writes() || PromotionPlan.HOME_PAGE.equals(d.kind))
			{
				continue;
			}
			final boolean form = PromotionPlan.FORM.equals(d.kind);
			final AdaptationTable table = form ? pSnapshot.formTable : pSnapshot.explorerTable;
			final Adaptation existing = form ? PromotionService.formRow(pSnapshot, d.key) : PromotionService.explorerRow(pSnapshot, d.key);
			final ValueContextForUpdate v = existing == null ? pContext.getContextForNewOccurrence(table) : pContext.getContext(existing.getAdaptationName());
			if (existing == null)
			{
				v.setValue(d.data.path("model").asText(), LayoutPaths.MODEL);
				v.setValue(d.data.path("table").asText(), LayoutPaths.TABLE);
			}
			v.setValue(d.data.path("label").isNull() ? null : d.data.path("label").asText(null), LayoutPaths.LABEL);
			v.setValue(Boolean.valueOf(d.data.path("active").asBoolean(true)), LayoutPaths.ACTIVE);
			v.setValue(PromotionPlan.storedText(d.data.get("layout")), LayoutPaths.LAYOUT);
			v.setValue(Integer.valueOf(PromotionService.nextVersion(existing, LayoutPaths.VERSION)), LayoutPaths.VERSION);
			v.setValue(pUser, LayoutPaths.UPDATED_BY);
			v.setValue(now, LayoutPaths.UPDATED_ON);
			final Adaptation saved = existing == null ? pContext.doCreateOccurrence(v, table) : pContext.doModifyContent(existing, v);
			if (!form)
			{
				final Integer id = (Integer) saved.get(LayoutPaths.ID);
				pExplorers.add(id);
				if (existing == null)
				{
					createdExplorers.put(d.key, id);
				}
			}
		}
		final Map<String, Adaptation> pages = new LinkedHashMap<String, Adaptation>();
		String lastDefault = null;
		for (final PromotionPlan.Decision d : pPlan.decisions)
		{
			if (!d.writes() || !PromotionPlan.HOME_PAGE.equals(d.kind))
			{
				continue;
			}
			final JsonNode data = PromotionPlan.keysToIds(d.data, k -> createdExplorers.containsKey(k) ? createdExplorers.get(k) : pSnapshot.explorerId(k), null);
			final PageRow row = pSnapshot.page(d.key);
			final Adaptation existing = row == null ? null : row.row;
			final ValueContextForUpdate v = existing == null ? pContext.getContextForNewOccurrence(pSnapshot.pageTable) : pContext.getContext(existing.getAdaptationName());
			if (existing == null)
			{
				v.setValue(d.key, HomePageStore.CODE);
			}
			final String label = data.path("label").asText("").trim();
			v.setValue(label.isEmpty() ? d.key : label, HomePageStore.LABEL);
			final boolean isDefault = data.path("isDefault").asBoolean(false);
			v.setValue(Boolean.valueOf(isDefault), HomePageStore.IS_DEFAULT);
			final String editors = data.path("editors").asText("").trim();
			v.setValue(editors.isEmpty() ? null : editors, HomePageStore.EDITORS);
			v.setValue(PromotionPlan.storedText(data.get("page")), HomePageStore.PAGE);
			v.setValue(Integer.valueOf(PromotionService.nextVersion(existing, HomePageStore.VERSION)), HomePageStore.VERSION);
			v.setValue(pUser, HomePageStore.UPDATED_BY);
			v.setValue(now, HomePageStore.UPDATED_ON);
			pages.put(d.key, existing == null ? pContext.doCreateOccurrence(v, pSnapshot.pageTable) : pContext.doModifyContent(existing, v));
			if (isDefault)
			{
				lastDefault = d.key;
			}
		}
		if (lastDefault != null)
		{
			// a single default page, as the builder keeps it
			final Map<String, Adaptation> all = new LinkedHashMap<String, Adaptation>();
			for (final PageRow r : pSnapshot.pages)
			{
				all.put(r.code, r.row);
			}
			all.putAll(pages);
			for (final Map.Entry<String, Adaptation> e : all.entrySet())
			{
				if (!lastDefault.equals(e.getKey()) && Boolean.TRUE.equals(e.getValue().get(HomePageStore.IS_DEFAULT)))
				{
					final ValueContextForUpdate v = pContext.getContext(e.getValue().getAdaptationName());
					v.setValue(Boolean.FALSE, HomePageStore.IS_DEFAULT);
					pContext.doModifyContent(e.getValue(), v);
				}
			}
		}
	}

	private static int nextVersion(final Adaptation pExisting, final Path pVersion)
	{
		final Object v = pExisting == null ? null : pExisting.get(pVersion);
		return v instanceof Integer ? ((Integer) v).intValue() + 1 : 1;
	}

	private static Adaptation formRow(final Snapshot pSnapshot, final String pKey)
	{
		final FormRow r = pSnapshot.formTarget(pKey);
		return r == null ? null : r.row;
	}

	private static Adaptation explorerRow(final Snapshot pSnapshot, final String pKey)
	{
		final List<ExplorerRow> rows = pSnapshot.explorersWithKey(pKey);
		return rows.size() == 1 ? rows.get(0).row : null;
	}

	// ---------------------------------------------------------------- what the dataset holds

	static final class FormRow
	{
		Adaptation row;
		int id;
		String model, table, label, layout, key;
		boolean active;
		/** A second layout of the same table: stored, never shown (the designer shows the first, in id order). */
		boolean notShown;
	}

	static final class ExplorerRow
	{
		Adaptation row;
		int id;
		String model, table, label, layout, key;
		boolean active;
	}

	static final class PageRow
	{
		Adaptation row;
		String code, label, editors, page;
		boolean isDefault;
	}

	/** The rows of the three tables, read once (reads only: it is also the {@link PromotionPlan.Target} of a check). */
	static final class Snapshot implements PromotionPlan.Target
	{
		final Repository repository;
		final AdaptationTable formTable, explorerTable, pageTable;
		final List<FormRow> forms = new ArrayList<FormRow>();
		final List<ExplorerRow> explorers = new ArrayList<ExplorerRow>();
		final List<PageRow> pages = new ArrayList<PageRow>();

		Snapshot(final Repository pRepository, final Adaptation pDataset)
		{
			this.repository = pRepository;
			this.formTable = Snapshot.table(pDataset, LayoutPaths.FORM_LAYOUT);
			this.explorerTable = Snapshot.table(pDataset, LayoutPaths.EXPLORER_LAYOUT);
			this.pageTable = Snapshot.table(pDataset, HomePageStore.TABLE);
			final Map<String, Integer> perTable = new HashMap<String, Integer>();
			for (final Adaptation a : Snapshot.rows(this.formTable))
			{
				final FormRow r = new FormRow();
				r.row = a;
				r.id = ((Integer) a.get(LayoutPaths.ID)).intValue();
				r.model = a.getString(LayoutPaths.MODEL);
				r.table = a.getString(LayoutPaths.TABLE);
				r.label = a.getString(LayoutPaths.LABEL);
				r.layout = a.getString(LayoutPaths.LAYOUT);
				r.active = Boolean.TRUE.equals(a.get(LayoutPaths.ACTIVE));
				this.forms.add(r);
			}
			this.forms.sort((x, y) -> Integer.compare(x.id, y.id));
			for (final FormRow r : this.forms)
			{
				final String group = PromotionPlan.formKey(r.model, r.table);
				final Integer seen = perTable.get(group);
				perTable.put(group, Integer.valueOf(seen == null ? 1 : seen.intValue() + 1));
				r.notShown = seen != null;
				r.key = r.notShown ? PromotionPlan.formKey(r.model, r.table, r.label) : group;
			}
			for (final Adaptation a : Snapshot.rows(this.explorerTable))
			{
				final ExplorerRow r = new ExplorerRow();
				r.row = a;
				r.id = ((Integer) a.get(LayoutPaths.ID)).intValue();
				r.model = a.getString(LayoutPaths.MODEL);
				r.table = a.getString(LayoutPaths.TABLE);
				r.label = a.getString(LayoutPaths.LABEL);
				r.layout = a.getString(LayoutPaths.LAYOUT);
				r.active = Boolean.TRUE.equals(a.get(LayoutPaths.ACTIVE));
				r.key = PromotionPlan.explorerKey(r.model, r.table, r.label);
				this.explorers.add(r);
			}
			this.explorers.sort((x, y) -> Integer.compare(x.id, y.id));
			for (final Adaptation a : Snapshot.rows(this.pageTable))
			{
				final PageRow r = new PageRow();
				r.row = a;
				r.code = a.getString(HomePageStore.CODE);
				r.label = a.getString(HomePageStore.LABEL);
				r.editors = a.getString(HomePageStore.EDITORS);
				r.page = a.getString(HomePageStore.PAGE);
				r.isDefault = Boolean.TRUE.equals(a.get(HomePageStore.IS_DEFAULT));
				this.pages.add(r);
			}
		}

		private static AdaptationTable table(final Adaptation pDataset, final Path pPath)
		{
			try
			{
				return pDataset.getSchemaNode().getNode(pPath) == null ? null : pDataset.getTable(pPath);
			}
			catch (final RuntimeException ex)
			{
				// a table of a later version of the module's model: not there until the restart that loads it
				return null;
			}
		}

		private static List<Adaptation> rows(final AdaptationTable pTable)
		{
			final List<Adaptation> out = new ArrayList<Adaptation>();
			if (pTable == null)
			{
				return out;
			}
			final RequestResult rows = pTable.createRequest().execute();
			try
			{
				for (Adaptation a; (a = rows.nextAdaptation()) != null;)
				{
					out.add(a);
				}
			}
			finally
			{
				rows.close();
			}
			return out;
		}

		static ObjectNode formData(final FormRow pRow)
		{
			final ObjectNode data = PromotionService.NODES.objectNode();
			data.put("model", pRow.model);
			data.put("table", pRow.table);
			data.put("label", pRow.label);
			data.put("active", pRow.active);
			data.set("layout", PromotionPlan.document(pRow.layout));
			return data;
		}

		static ObjectNode explorerData(final ExplorerRow pRow)
		{
			final ObjectNode data = PromotionService.NODES.objectNode();
			data.put("model", pRow.model);
			data.put("table", pRow.table);
			data.put("label", pRow.label);
			data.put("active", pRow.active);
			data.set("layout", PromotionPlan.document(pRow.layout));
			return data;
		}

		/** A page's data, its explorer ids written by key (an id of no explorer here becomes empty and goes in {@code pUnknown}). */
		JsonNode pageData(final PageRow pRow, final Set<String> pKeys, final List<Integer> pUnknown)
		{
			final ObjectNode data = PromotionService.NODES.objectNode();
			data.put("code", pRow.code);
			data.put("label", pRow.label);
			data.put("isDefault", pRow.isDefault);
			data.put("editors", pRow.editors);
			data.set("page", PromotionPlan.document(pRow.page));
			return PromotionPlan.idsToKeys(data, id -> {
				for (final ExplorerRow e : this.explorers)
				{
					if (e.id == id.intValue())
					{
						return e.key;
					}
				}
				return null;
			}, pKeys, pUnknown);
		}

		List<FormRow> formsWithKey(final String pKey)
		{
			final List<FormRow> out = new ArrayList<FormRow>();
			for (final FormRow r : this.forms)
			{
				if (r.key.equals(pKey))
				{
					out.add(r);
				}
			}
			return out;
		}

		int formKeyCount(final String pKey)
		{
			return this.formsWithKey(pKey).size();
		}

		/**
		 * The row a form key names on this instance: {@code model|table} = the layout the designer shows (the first one);
		 * {@code model|table|label} = the layout of that table with that label. Null when none, or several have the label.
		 */
		FormRow formTarget(final String pKey)
		{
			final List<FormRow> rows = this.formMatches(pKey);
			return rows.size() == 1 ? rows.get(0) : null;
		}

		private List<FormRow> formMatches(final String pKey)
		{
			final List<FormRow> out = new ArrayList<FormRow>();
			final String[] parts = PromotionPlan.split(pKey);
			if (parts == null)
			{
				return out;
			}
			for (final FormRow r : this.forms)
			{
				if (parts[0].equals(r.model) && parts[1].equals(r.table) && (parts[2] == null || parts[2].equals(r.label == null ? "" : r.label)))
				{
					out.add(r);
					if (parts[2] == null)
					{
						break;
					}
				}
			}
			return out;
		}

		List<ExplorerRow> explorersWithKey(final String pKey)
		{
			final List<ExplorerRow> out = new ArrayList<ExplorerRow>();
			for (final ExplorerRow r : this.explorers)
			{
				if (r.key.equals(pKey))
				{
					out.add(r);
				}
			}
			return out;
		}

		Integer explorerId(final String pKey)
		{
			final List<ExplorerRow> rows = this.explorersWithKey(pKey);
			return rows.size() == 1 ? Integer.valueOf(rows.get(0).id) : null;
		}

		PageRow page(final String pCode)
		{
			for (final PageRow r : this.pages)
			{
				if (r.code != null && r.code.equals(pCode))
				{
					return r;
				}
			}
			return null;
		}

		@Override
		public boolean has(final String pKind)
		{
			if (PromotionPlan.FORM.equals(pKind))
			{
				return this.formTable != null;
			}
			if (PromotionPlan.EXPLORER.equals(pKind))
			{
				return this.explorerTable != null;
			}
			return this.pageTable != null;
		}

		@Override
		public PromotionPlan.Existing find(final String pKind, final String pKey)
		{
			if (PromotionPlan.FORM.equals(pKind))
			{
				final List<FormRow> rows = this.formMatches(pKey);
				if (rows.isEmpty())
				{
					return null;
				}
				if (rows.size() > 1)
				{
					return new PromotionPlan.Existing(null, "Several form layouts of this table have this label on this instance: rename one in the designer.");
				}
				return new PromotionPlan.Existing(Snapshot.formData(rows.get(0)), null);
			}
			if (PromotionPlan.EXPLORER.equals(pKind))
			{
				final List<ExplorerRow> rows = this.explorersWithKey(pKey);
				if (rows.isEmpty())
				{
					return null;
				}
				if (rows.size() > 1)
				{
					return new PromotionPlan.Existing(null, "Several explorers of this table have this label on this instance: rename one in the designer.");
				}
				return new PromotionPlan.Existing(Snapshot.explorerData(rows.get(0)), null);
			}
			final PageRow row = this.page(pKey);
			return row == null ? null : new PromotionPlan.Existing(this.pageData(row, null, null), null);
		}

		@Override
		public boolean explorerExists(final String pKey)
		{
			return this.explorerId(pKey) != null;
		}

		@Override
		public int formRows(final String pModel, final String pTable)
		{
			int n = 0;
			for (final FormRow r : this.forms)
			{
				n += pModel.equals(r.model) && pTable.equals(r.table) ? 1 : 0;
			}
			return n;
		}

		@Override
		public boolean dataspaceExists(final String pKey)
		{
			try
			{
				return this.repository.lookupHome(HomeKey.forBranchName(pKey)) != null;
			}
			catch (final RuntimeException ex)
			{
				return false;
			}
		}

		@Override
		public String defaultHomePage()
		{
			for (final PageRow r : this.pages)
			{
				if (r.isDefault)
				{
					return r.code;
				}
			}
			return null;
		}
	}
}
