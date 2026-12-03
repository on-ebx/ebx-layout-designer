package com.on.ebx.layout.designer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

/**
 * What the promotion provider ({@link PromotionProvider}) decides, without EBX: the business keys of the items, the canonical
 * form and hash of an item's data, the references to explorers written by key, the dataspace changes, and the plan of a check
 * or an import against what the target holds ({@link Target}). The EBX side ({@link PromotionService}) reads the rows and
 * writes; everything here is tested offline ({@code PromotionTest}).
 * <p>
 * Contract {@code ebx-promotion.provider} 1.0.0 (ebx-connectors {@code docs/PROMOTION.md}). Kinds: {@value #FORM} (key
 * {@code model|table}, or {@code model|table|label} for a second layout of the same table), {@value #EXPLORER} (key
 * {@code model|table|label}) and {@value #HOME_PAGE} (key = the page code). Personal arrangements, personal pages, read
 * announcements and favourites are never moved.
 */
final class PromotionPlan
{
	static final String MODULE = "ebx-layout-designer";
	static final String CONTRACT = "1.0.0";
	static final String FORM = "form";
	static final String EXPLORER = "explorer";
	static final String HOME_PAGE = "homePage";
	static final List<String> KINDS = Collections.unmodifiableList(Arrays.asList(PromotionPlan.FORM, PromotionPlan.EXPLORER, PromotionPlan.HOME_PAGE));

	/** A reference to an explorer, as written in an exported item: {@code {"explorerKey": "<model|table|label>"}}. */
	static final String REF_FIELD = "explorerKey";
	/** The home page blocks whose {@code explorer} setting holds an explorer id (HOME-PAGE.md: search, suspects). */
	static final Set<String> EXPLORER_BLOCKS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList("search", "suspects")));
	/** The setting of a block or a link that names a dataspace (home pages: {@code ds}). */
	static final String DATASPACE_FIELD = "ds";

	static final String CREATED = "created";
	static final String UPDATED = "updated";
	static final String UNCHANGED = "unchanged";
	static final String KEPT = "kept";
	static final String REFUSED = "refused";

	private static final ObjectMapper JSON = new ObjectMapper();
	private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

	private PromotionPlan()
	{
	}

	/** A refusal of the whole request: an error of the contract, {@code type} one of its error types. */
	static final class Refusal extends Exception
	{
		private static final long serialVersionUID = 1L;
		final String type;

		Refusal(final String pType, final String pMessage)
		{
			super(pMessage);
			this.type = pType;
		}
	}

	// ---------------------------------------------------------------- keys

	/** The key of the form layout the designer shows for a table (the first row of the table, in id order). */
	static String formKey(final String pModel, final String pTable)
	{
		return PromotionPlan.text(pModel) + "|" + PromotionPlan.text(pTable);
	}

	/** The key of another layout of the same table (never shown: the designer shows the first). */
	static String formKey(final String pModel, final String pTable, final String pLabel)
	{
		return PromotionPlan.formKey(pModel, pTable) + "|" + PromotionPlan.text(pLabel);
	}

	static String explorerKey(final String pModel, final String pTable, final String pLabel)
	{
		return PromotionPlan.text(pModel) + "|" + PromotionPlan.text(pTable) + "|" + PromotionPlan.text(pLabel);
	}

	/**
	 * A key cut in model, table and label (null when the key has two parts): a model ({@code urn:ebx:…}) and a table path
	 * never hold a {@code |}, a label may; null when the key has fewer than two parts.
	 */
	static String[] split(final String pKey)
	{
		if (pKey == null)
		{
			return null;
		}
		final String[] parts = pKey.split("\\|", 3);
		if (parts.length < 2 || parts[0].isEmpty() || parts[1].isEmpty())
		{
			return null;
		}
		return new String[] { parts[0], parts[1], parts.length == 3 ? parts[2] : null };
	}

	private static String text(final String pValue)
	{
		return pValue == null ? "" : pValue;
	}

	// ---------------------------------------------------------------- canonical form and hash

	/** A copy whose objects have their keys in sorted order (arrays keep theirs). */
	static JsonNode canonical(final JsonNode pNode)
	{
		if (pNode == null)
		{
			return PromotionPlan.NODES.nullNode();
		}
		if (pNode.isObject())
		{
			final ObjectNode out = PromotionPlan.NODES.objectNode();
			final TreeSet<String> names = new TreeSet<String>();
			pNode.fieldNames().forEachRemaining(names::add);
			for (final String name : names)
			{
				out.set(name, PromotionPlan.canonical(pNode.get(name)));
			}
			return out;
		}
		if (pNode.isArray())
		{
			final ArrayNode out = PromotionPlan.NODES.arrayNode();
			for (final JsonNode n : pNode)
			{
				out.add(PromotionPlan.canonical(n));
			}
			return out;
		}
		return pNode;
	}

	static String canonicalText(final JsonNode pNode)
	{
		try
		{
			return PromotionPlan.JSON.writeValueAsString(PromotionPlan.canonical(pNode));
		}
		catch (final Exception ex)
		{
			throw new IllegalStateException("cannot write JSON: " + ex.getMessage(), ex);
		}
	}

	/** SHA-256, in lower-case hexadecimal, of the canonical JSON text (UTF-8). */
	static String hash(final JsonNode pData)
	{
		try
		{
			final byte[] digest = MessageDigest.getInstance("SHA-256").digest(PromotionPlan.canonicalText(pData).getBytes(StandardCharsets.UTF_8));
			final StringBuilder out = new StringBuilder(64);
			for (final byte b : digest)
			{
				out.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
			}
			return out.toString();
		}
		catch (final NoSuchAlgorithmException ex)
		{
			throw new IllegalStateException("SHA-256 is not available", ex);
		}
	}

	/** A stored JSON text as a node; the text itself when it is not JSON (it moves as it is). */
	static JsonNode document(final String pText)
	{
		if (pText == null || pText.trim().isEmpty())
		{
			return PromotionPlan.NODES.nullNode();
		}
		try
		{
			final JsonNode node = PromotionPlan.JSON.readTree(pText);
			return node == null ? TextNode.valueOf(pText) : node;
		}
		catch (final Exception ex)
		{
			return TextNode.valueOf(pText);
		}
	}

	/** The text to store for a document of an item: a text as it is, JSON compact, null for null. */
	static String storedText(final JsonNode pDocument)
	{
		if (pDocument == null || pDocument.isNull() || pDocument.isMissingNode())
		{
			return null;
		}
		if (pDocument.isTextual())
		{
			return pDocument.asText();
		}
		try
		{
			return PromotionPlan.JSON.writeValueAsString(pDocument);
		}
		catch (final Exception ex)
		{
			throw new IllegalStateException("cannot write JSON: " + ex.getMessage(), ex);
		}
	}

	// ---------------------------------------------------------------- references to explorers

	/** The explorer id a block setting holds (a number, or a text of digits); null for none. */
	static Integer explorerId(final JsonNode pValue)
	{
		if (pValue == null || pValue.isNull())
		{
			return null;
		}
		if (pValue.isIntegralNumber() && pValue.canConvertToInt())
		{
			return Integer.valueOf(pValue.asInt());
		}
		if (pValue.isTextual() && pValue.asText().trim().matches("[0-9]{1,9}"))
		{
			return Integer.valueOf(pValue.asText().trim());
		}
		return null;
	}

	/** The explorer key a reference written by key holds; null when the value is not such a reference. */
	static String explorerRef(final JsonNode pValue)
	{
		if (pValue == null || !pValue.isObject() || pValue.size() != 1 || !pValue.path(PromotionPlan.REF_FIELD).isTextual())
		{
			return null;
		}
		return pValue.path(PromotionPlan.REF_FIELD).asText();
	}

	static ObjectNode ref(final String pKey)
	{
		final ObjectNode out = PromotionPlan.NODES.objectNode();
		out.put(PromotionPlan.REF_FIELD, pKey);
		return out;
	}

	private static boolean explorerBlock(final JsonNode pNode)
	{
		return pNode.isObject() && pNode.has(PromotionPlan.EXPLORER) && PromotionPlan.EXPLORER_BLOCKS.contains(pNode.path("type").asText(""));
	}

	/**
	 * A copy of the data where every explorer id held by a block ({@code search}, {@code suspects}, standard page and variants)
	 * is written as {@code {"explorerKey": key}}. An id {@code pIdToKey} does not know becomes {@code ""} (no explorer: the block
	 * opens its table) and is added to {@code pUnknown}; every key written is added to {@code pKeys}.
	 */
	static JsonNode idsToKeys(final JsonNode pData, final Function<Integer, String> pIdToKey, final Set<String> pKeys, final List<Integer> pUnknown)
	{
		if (pData == null)
		{
			return null;
		}
		final JsonNode copy = pData.deepCopy();
		PromotionPlan.walk(copy, block -> {
			final Integer id = PromotionPlan.explorerId(block.get(PromotionPlan.EXPLORER));
			if (id == null)
			{
				return;
			}
			final String key = pIdToKey.apply(id);
			if (key == null)
			{
				((ObjectNode) block).put(PromotionPlan.EXPLORER, "");
				if (pUnknown != null)
				{
					pUnknown.add(id);
				}
			}
			else
			{
				((ObjectNode) block).set(PromotionPlan.EXPLORER, PromotionPlan.ref(key));
				if (pKeys != null)
				{
					pKeys.add(key);
				}
			}
		});
		return copy;
	}

	/** Every explorer key the data refers to (written by key), in the order met. */
	static Set<String> explorerKeys(final JsonNode pData)
	{
		final Set<String> out = new LinkedHashSet<String>();
		PromotionPlan.walk(pData, block -> {
			final String key = PromotionPlan.explorerRef(block.get(PromotionPlan.EXPLORER));
			if (key != null)
			{
				out.add(key);
			}
		});
		return out;
	}

	/** A copy where each reference whose key {@code pKeep} refuses becomes {@code ""} (the block opens its table). */
	static JsonNode dropRefs(final JsonNode pData, final Predicate<String> pKeep)
	{
		if (pData == null)
		{
			return null;
		}
		final JsonNode copy = pData.deepCopy();
		PromotionPlan.walk(copy, block -> {
			final String key = PromotionPlan.explorerRef(block.get(PromotionPlan.EXPLORER));
			if (key != null && !pKeep.test(key))
			{
				((ObjectNode) block).put(PromotionPlan.EXPLORER, "");
			}
		});
		return copy;
	}

	/**
	 * A copy where every reference written by key becomes the target's explorer id; a key {@code pKeyToId} does not resolve
	 * becomes {@code ""} and is added to {@code pUnresolved}.
	 */
	static JsonNode keysToIds(final JsonNode pData, final Function<String, Integer> pKeyToId, final List<String> pUnresolved)
	{
		if (pData == null)
		{
			return null;
		}
		final JsonNode copy = pData.deepCopy();
		PromotionPlan.walk(copy, block -> {
			final String key = PromotionPlan.explorerRef(block.get(PromotionPlan.EXPLORER));
			if (key == null)
			{
				return;
			}
			final Integer id = pKeyToId.apply(key);
			if (id == null)
			{
				((ObjectNode) block).put(PromotionPlan.EXPLORER, "");
				if (pUnresolved != null)
				{
					pUnresolved.add(key);
				}
			}
			else
			{
				((ObjectNode) block).set(PromotionPlan.EXPLORER, IntNode.valueOf(id.intValue()));
			}
		});
		return copy;
	}

	private interface Visitor
	{
		void block(JsonNode pBlock);
	}

	/** Calls the visitor on every object of the tree that is a block opening an explorer. */
	private static void walk(final JsonNode pNode, final Visitor pVisitor)
	{
		if (pNode == null)
		{
			return;
		}
		if (pNode.isObject())
		{
			if (PromotionPlan.explorerBlock(pNode))
			{
				pVisitor.block(pNode);
			}
			for (final Iterator<Map.Entry<String, JsonNode>> it = pNode.fields(); it.hasNext();)
			{
				final Map.Entry<String, JsonNode> e = it.next();
				if (!(PromotionPlan.explorerBlock(pNode) && PromotionPlan.EXPLORER.equals(e.getKey())))
				{
					PromotionPlan.walk(e.getValue(), pVisitor);
				}
			}
		}
		else if (pNode.isArray())
		{
			for (final JsonNode n : pNode)
			{
				PromotionPlan.walk(n, pVisitor);
			}
		}
	}

	// ---------------------------------------------------------------- dataspaces

	/** The dataspace change of the options: source key to target key, {@code B} prefix and empty targets dropped. */
	static Map<String, String> dataspaceMap(final JsonNode pOption) throws Refusal
	{
		final Map<String, String> out = new HashMap<String, String>();
		if (pOption == null || pOption.isNull() || pOption.isMissingNode())
		{
			return out;
		}
		if (!pOption.isObject())
		{
			throw new Refusal("INVALID_REQUEST", "options.dataspaces must be an object {\"<source dataspace>\": \"<target dataspace or empty>\"}.");
		}
		for (final Iterator<Map.Entry<String, JsonNode>> it = pOption.fields(); it.hasNext();)
		{
			final Map.Entry<String, JsonNode> e = it.next();
			if (!e.getValue().isNull() && !e.getValue().isTextual())
			{
				throw new Refusal("INVALID_REQUEST", "options.dataspaces." + e.getKey() + " must be a text (the target dataspace, or empty to keep it).");
			}
			final String to = PromotionPlan.bare(e.getValue().asText("").trim());
			if (!to.isEmpty())
			{
				out.put(PromotionPlan.bare(e.getKey().trim()), to);
			}
		}
		return out;
	}

	/** A dataspace key without the {@code B} that Data Services puts in front of it. */
	static String bare(final String pKey)
	{
		return pKey == null ? "" : pKey.replaceFirst("^B(?=[A-Z])", "");
	}

	/** A copy where every {@code ds} text the map names is changed; every dataspace named (after the change) goes in {@code pNamed}. */
	static JsonNode mapDataspaces(final JsonNode pData, final Map<String, String> pMap, final Set<String> pNamed)
	{
		if (pData == null)
		{
			return null;
		}
		final JsonNode copy = pData.deepCopy();
		PromotionPlan.dataspaces(copy, pMap, pNamed);
		return copy;
	}

	/**
	 * The distinct dataspaces the data names ({@code ds} of home page blocks, variants included), as written, {@code B} prefix
	 * dropped; an empty {@code ds} (a block not set yet) is not listed.
	 */
	static Set<String> namedDataspaces(final JsonNode pData)
	{
		final Set<String> out = new TreeSet<String>();
		if (pData != null)
		{
			PromotionPlan.dataspaces(pData.deepCopy(), java.util.Collections.<String, String> emptyMap(), out);
		}
		return out;
	}

	private static void dataspaces(final JsonNode pNode, final Map<String, String> pMap, final Set<String> pNamed)
	{
		if (pNode.isObject())
		{
			final ObjectNode object = (ObjectNode) pNode;
			final JsonNode ds = object.get(PromotionPlan.DATASPACE_FIELD);
			if (ds != null && ds.isTextual() && !ds.asText().trim().isEmpty())
			{
				final String raw = ds.asText().trim();
				final String to = pMap.get(PromotionPlan.bare(raw));
				if (to != null)
				{
					object.put(PromotionPlan.DATASPACE_FIELD, to);
				}
				if (pNamed != null)
				{
					pNamed.add(to != null ? to : PromotionPlan.bare(raw));
				}
			}
			for (final JsonNode child : object)
			{
				PromotionPlan.dataspaces(child, pMap, pNamed);
			}
		}
		else if (pNode.isArray())
		{
			for (final JsonNode child : pNode)
			{
				PromotionPlan.dataspaces(child, pMap, pNamed);
			}
		}
	}

	// ---------------------------------------------------------------- the plan

	/** What the target holds, read by {@link PromotionService} (or a fake in the tests). Reads only. */
	interface Target
	{
		/** True when the target's dataset has the table of this kind. */
		boolean has(String pKind);

		/** The item of this key on the target, its data in the exported form (references by key); null when absent. */
		Existing find(String pKind, String pKey);

		/** True when exactly one explorer of the target has this key. */
		boolean explorerExists(String pKey);

		/** Number of form layout rows of this model and table on the target. */
		int formRows(String pModel, String pTable);

		boolean dataspaceExists(String pKey);

		/** The code of the target's default home page; null for none. */
		String defaultHomePage();
	}

	/** An item found on the target. */
	static final class Existing
	{
		final JsonNode data;
		/** Not null when several rows have the key: why the item cannot be written. */
		final String ambiguous;

		Existing(final JsonNode pData, final String pAmbiguous)
		{
			this.data = pData;
			this.ambiguous = pAmbiguous;
		}
	}

	/** What happens to one item. */
	static final class Decision
	{
		final String kind, key, label;
		String action;
		String note;
		/** The data to write (dataspaces changed, references by key, unresolvable ones emptied); null when refused. */
		JsonNode data;

		Decision(final String pKind, final String pKey, final String pLabel)
		{
			this.kind = pKind;
			this.key = pKey;
			this.label = pLabel;
		}

		boolean writes()
		{
			return PromotionPlan.CREATED.equals(this.action) || PromotionPlan.UPDATED.equals(this.action);
		}

		private Decision refuse(final String pNote)
		{
			this.action = PromotionPlan.REFUSED;
			this.note = pNote;
			this.data = null;
			return this;
		}
	}

	/** The answer of check and import. */
	static final class Plan
	{
		final List<Decision> decisions = new ArrayList<Decision>();
		final List<String> warnings = new ArrayList<String>();
		/** Not null: nothing at all is written. */
		String error;
		/** The dataspaces the section names, as written in the file (before options.dataspaces), with whether each exists here. */
		final Map<String, Boolean> dataspaces = new java.util.TreeMap<String, Boolean>();

		boolean writesAnything()
		{
			if (this.error != null)
			{
				return false;
			}
			for (final Decision d : this.decisions)
			{
				if (d.writes())
				{
					return true;
				}
			}
			return false;
		}

		ObjectNode toJson()
		{
			final ObjectNode out = PromotionPlan.NODES.objectNode();
			final ArrayNode items = out.putArray("items");
			for (final Decision d : this.decisions)
			{
				final ObjectNode item = items.addObject();
				item.put("kind", d.kind);
				item.put("key", d.key);
				item.put("label", d.label);
				item.put("action", d.action);
				if (d.note != null)
				{
					item.put("note", d.note);
				}
			}
			final ArrayNode warnings = out.putArray("warnings");
			for (final String w : this.warnings)
			{
				warnings.add(w);
			}
			out.putArray("secretsToEnter");
			final ArrayNode named = out.putArray("dataspaces");
			for (final Map.Entry<String, Boolean> e : this.dataspaces.entrySet())
			{
				final ObjectNode d = named.addObject();
				d.put("name", e.getKey());
				d.put("exists", e.getValue().booleanValue());
			}
			if (this.error != null)
			{
				out.put("error", this.error);
			}
			return out;
		}
	}

	/**
	 * The plan of a check or an import: what would happen to each item of the section against the target. Refuses the request
	 * (an error of the contract) only when it is not a section of this module; an item that cannot be written is {@code refused}
	 * with a note, two items with the same key make the whole plan an {@code error}.
	 */
	static Plan plan(final JsonNode pSection, final JsonNode pOptions, final Target pTarget) throws Refusal
	{
		if (pSection == null || !pSection.isObject())
		{
			throw new Refusal("INVALID_REQUEST", "params.section must be the section of this module from an export (an object).");
		}
		final String module = pSection.path("module").asText("");
		if (!PromotionPlan.MODULE.equals(module))
		{
			throw new Refusal("INVALID_REQUEST", "This section is for module '" + module + "', not " + PromotionPlan.MODULE + ": give each provider its own section.");
		}
		final String contract = pSection.path("contract").asText(PromotionPlan.CONTRACT);
		if (!contract.split("\\.")[0].equals(PromotionPlan.CONTRACT.split("\\.")[0]))
		{
			throw new Refusal("INVALID_REQUEST", "The section was written for contract " + contract + "; this module reads " + PromotionPlan.CONTRACT
				+ ". Export it again from a version of the module that speaks this contract.");
		}
		final JsonNode items = pSection.get("items");
		if (items == null || !items.isArray())
		{
			throw new Refusal("INVALID_REQUEST", "section.items must be a list of items.");
		}
		final JsonNode options = pOptions == null || pOptions.isNull() || pOptions.isMissingNode() ? PromotionPlan.NODES.objectNode() : pOptions;
		if (!options.isObject())
		{
			throw new Refusal("INVALID_REQUEST", "params.options must be an object.");
		}
		final JsonNode keep = options.get("keepExisting");
		if (keep != null && !keep.isNull() && !keep.isBoolean())
		{
			throw new Refusal("INVALID_REQUEST", "options.keepExisting must be true or false.");
		}
		final boolean keepExisting = keep != null && keep.asBoolean(false);
		final Map<String, String> dataspaces = PromotionPlan.dataspaceMap(options.get("dataspaces"));

		final Plan plan = new Plan();
		final Set<String> seen = new HashSet<String>();
		final Map<Decision, JsonNode> pending = new LinkedHashMap<Decision, JsonNode>();
		// first the forms and explorers, then the home pages: a page refers to explorers, written before it
		for (final JsonNode item : items)
		{
			final String kind = item.path("kind").asText("");
			final String key = item.path("key").asText("");
			final String label = item.path("label").asText(key);
			final Decision d = new Decision(kind, key, label);
			plan.decisions.add(d);
			if (!PromotionPlan.KINDS.contains(kind))
			{
				d.refuse("Unknown kind '" + kind + "': this module offers " + PromotionPlan.KINDS + ".");
				continue;
			}
			if (key.isEmpty())
			{
				d.refuse("The item has no key.");
				continue;
			}
			if (!seen.add(kind + " " + key))
			{
				d.refuse("A second item with the same kind and key.");
				plan.error = "The section holds two items '" + kind + " " + key + "': export it again (one item per key).";
				continue;
			}
			final JsonNode data = item.get("data");
			if (data == null || !data.isObject())
			{
				d.refuse("The item has no data: export it again.");
				continue;
			}
			final String given = item.path("hash").asText("");
			if (!given.isEmpty() && !given.equals(PromotionPlan.hash(data)))
			{
				plan.warnings.add(kind + " " + key + ": its data no longer matches the hash written at the export (the file was changed by hand).");
			}
			for (final String ds : PromotionPlan.namedDataspaces(data))
			{
				if (!plan.dataspaces.containsKey(ds))
				{
					plan.dataspaces.put(ds, Boolean.valueOf(pTarget.dataspaceExists(ds)));
				}
			}
			final Set<String> named = new TreeSet<String>();
			final JsonNode mapped = PromotionPlan.mapDataspaces(data, dataspaces, named);
			for (final String ds : named)
			{
				if (!pTarget.dataspaceExists(ds))
				{
					plan.warnings.add(kind + " " + key + " names the dataspace '" + ds + "', which does not exist on this instance"
						+ " (options.dataspaces changes a dataspace's key).");
				}
			}
			final String invalid = PromotionPlan.invalid(kind, key, mapped);
			if (invalid != null)
			{
				d.refuse(invalid);
				continue;
			}
			if (!pTarget.has(kind))
			{
				d.refuse("This instance's Layout Designer has no table for this kind yet: install its current version and restart ON EBX once.");
				continue;
			}
			pending.put(d, mapped);
		}
		// explorers this section writes or finds: a page's reference to them resolves
		final Set<String> sectionExplorers = new HashSet<String>();
		final Set<String> defaults = new LinkedHashSet<String>();
		for (final Map.Entry<Decision, JsonNode> e : pending.entrySet())
		{
			final Decision d = e.getKey();
			if (!PromotionPlan.HOME_PAGE.equals(d.kind))
			{
				PromotionPlan.decide(d, e.getValue(), pTarget, keepExisting);
				if (PromotionPlan.EXPLORER.equals(d.kind) && !PromotionPlan.REFUSED.equals(d.action))
				{
					sectionExplorers.add(d.key);
				}
			}
		}
		for (final Map.Entry<Decision, JsonNode> e : pending.entrySet())
		{
			final Decision d = e.getKey();
			if (!PromotionPlan.HOME_PAGE.equals(d.kind))
			{
				continue;
			}
			final List<String> lost = new ArrayList<String>();
			final JsonNode data = PromotionPlan.dropRefs(e.getValue(), k -> {
				final boolean ok = sectionExplorers.contains(k) || pTarget.explorerExists(k);
				if (!ok)
				{
					lost.add(k);
				}
				return ok;
			});
			for (final String k : new LinkedHashSet<String>(lost))
			{
				plan.warnings.add("Home page " + d.key + ": a block opens the explorer '" + k + "', which is neither on this instance (or not once) nor in this file:"
					+ " the block will open its table instead. Add the explorer to the export, or fix the block after the import.");
			}
			PromotionPlan.decide(d, data, pTarget, keepExisting);
			if (d.writes() && data.path("isDefault").asBoolean(false))
			{
				defaults.add(d.key);
			}
		}
		if (defaults.size() > 1)
		{
			final List<String> codes = new ArrayList<String>(defaults);
			plan.warnings.add("Several home pages of this file are the default page " + codes + ": only the last one written, " + codes.get(codes.size() - 1)
				+ ", stays the default.");
		}
		if (!defaults.isEmpty())
		{
			final String now = pTarget.defaultHomePage();
			final String last = new ArrayList<String>(defaults).get(defaults.size() - 1);
			if (now != null && !now.equals(last))
			{
				plan.warnings.add("Home page " + last + " becomes the default page of this instance; " + now + " no longer is.");
			}
		}
		if (plan.error != null)
		{
			for (final Decision d : plan.decisions)
			{
				if (d.writes())
				{
					d.note = d.note == null ? "Not written: the section is refused as a whole." : d.note;
				}
			}
		}
		return plan;
	}

	/** Why the data of an item cannot be written (null when it can): what each kind needs, and a key that matches the data. */
	static String invalid(final String pKind, final String pKey, final JsonNode pData)
	{
		if (PromotionPlan.HOME_PAGE.equals(pKind))
		{
			final String code = pData.path("code").asText("");
			if (!code.matches(HomePageStore.CODE_PATTERN))
			{
				return "A home page code is 1 to 80 letters, digits, '_', '.' or '-': '" + code + "' is not.";
			}
			if (!code.equals(pKey))
			{
				return "The key '" + pKey + "' does not match the page code '" + code + "': export it again.";
			}
			final JsonNode page = pData.get("page");
			if (page == null || !(page.isObject() || page.isTextual()))
			{
				return "The page has no content (data.page).";
			}
			final String text = PromotionPlan.storedText(page);
			if (text != null && text.length() > HomePageStore.MAX_PAGE_CHARS)
			{
				return "The page is too big (" + text.length() / 1024 + " KB): use image addresses rather than imported images.";
			}
			return null;
		}
		final String model = pData.path("model").asText("");
		final String table = pData.path("table").asText("");
		if (model.isEmpty() || table.isEmpty() || model.contains("|") || table.contains("|"))
		{
			return "The data names no data model or no table (data.model, data.table).";
		}
		final JsonNode layout = pData.get("layout");
		if (layout == null || !(layout.isObject() || layout.isTextual()))
		{
			return "The item has no layout (data.layout).";
		}
		final String label = pData.path("label").isNull() ? null : pData.path("label").asText(null);
		if (PromotionPlan.FORM.equals(pKind))
		{
			if (!pKey.equals(PromotionPlan.formKey(model, table)) && !pKey.equals(PromotionPlan.formKey(model, table, label)))
			{
				return "The key '" + pKey + "' does not match the model, table and label of the data: export it again.";
			}
			return null;
		}
		if (!pKey.equals(PromotionPlan.explorerKey(model, table, label)))
		{
			return "The key '" + pKey + "' does not match the model, table and label of the data: export it again.";
		}
		return null;
	}

	private static void decide(final Decision pDecision, final JsonNode pData, final Target pTarget, final boolean pKeepExisting)
	{
		final Existing existing = pTarget.find(pDecision.kind, pDecision.key);
		if (existing != null && existing.ambiguous != null)
		{
			pDecision.refuse(existing.ambiguous);
			return;
		}
		pDecision.data = pData;
		if (existing == null)
		{
			pDecision.action = PromotionPlan.CREATED;
			if (PromotionPlan.FORM.equals(pDecision.kind))
			{
				final String[] parts = PromotionPlan.split(pDecision.key);
				if (parts != null && parts[2] != null && pTarget.formRows(parts[0], parts[1]) > 0)
				{
					pDecision.note = "This table already has a form layout here: the designer shows the first one, so this one will be stored but not shown.";
				}
			}
			return;
		}
		if (PromotionPlan.hash(existing.data).equals(PromotionPlan.hash(pData)))
		{
			pDecision.action = PromotionPlan.UNCHANGED;
			return;
		}
		if (pKeepExisting)
		{
			pDecision.action = PromotionPlan.KEPT;
			pDecision.note = "On this instance and different: left as it is (keepExisting).";
			return;
		}
		pDecision.action = PromotionPlan.UPDATED;
	}
}
