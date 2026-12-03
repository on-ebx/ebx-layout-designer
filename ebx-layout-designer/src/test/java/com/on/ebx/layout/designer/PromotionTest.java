package com.on.ebx.layout.designer;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.management.MBeanServer;
import javax.management.ObjectName;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orchestranetworks.service.Session;

/**
 * The promotion provider without a server (contract ebx-promotion.provider 1.0.0): business keys, canonical hash, explorer
 * references written by key and resolved back, dataspace changes, the plan of a check against a target, the JSON envelope and
 * its refusals, the MBean through the platform MBean server. Run by tools/test.sh.
 */
public final class PromotionTest
{
	private static final ObjectMapper JSON = new ObjectMapper();
	private static int failures;
	private static int checks;

	public static void main(final String[] pArgs) throws Exception
	{
		PromotionTest.keys();
		PromotionTest.hash();
		PromotionTest.references();
		PromotionTest.dataspaces();
		PromotionTest.namedDataspaces();
		PromotionTest.plan();
		PromotionTest.envelope();
		PromotionTest.mbean();
		PromotionTest.sources();
		if (PromotionTest.failures > 0)
		{
			System.out.println(PromotionTest.failures + " of " + PromotionTest.checks + " promotion check(s) failed");
			System.exit(1);
		}
		System.out.println("promotion checks passed (" + PromotionTest.checks + ")");
	}

	private static void keys()
	{
		final String model = "urn:ebx:publication:Companies";
		PromotionTest.check("form key", (model + "|/root/Company").equals(PromotionPlan.formKey(model, "/root/Company")));
		PromotionTest.check("second form key carries the label", (model + "|/root/Company|Light").equals(PromotionPlan.formKey(model, "/root/Company", "Light")));
		PromotionTest.check("explorer key, empty label", (model + "|/root/Company|").equals(PromotionPlan.explorerKey(model, "/root/Company", null)));
		final String[] two = PromotionPlan.split(model + "|/root/Company");
		PromotionTest.check("split two parts", two != null && model.equals(two[0]) && "/root/Company".equals(two[1]) && two[2] == null);
		final String[] three = PromotionPlan.split(model + "|/root/Company|A | B");
		PromotionTest.check("split keeps a pipe in the label", three != null && "A | B".equals(three[2]));
		PromotionTest.check("split empty label", "".equals(PromotionPlan.split(model + "|/root/T|")[2]));
		PromotionTest.check("split refuses one part", PromotionPlan.split("home") == null && PromotionPlan.split("|/root/T") == null);
	}

	private static void hash() throws Exception
	{
		final JsonNode a = PromotionTest.JSON.readTree("{\"b\":1,\"a\":{\"y\":[3,{\"q\":1,\"p\":2}],\"x\":\"é\"}}");
		final JsonNode b = PromotionTest.JSON.readTree("{\"a\":{\"x\":\"é\",\"y\":[3,{\"p\":2,\"q\":1}]},\"b\":1}");
		PromotionTest.check("canonical text sorts keys", "{\"a\":{\"x\":\"é\",\"y\":[3,{\"p\":2,\"q\":1}]},\"b\":1}".equals(PromotionPlan.canonicalText(a)));
		PromotionTest.check("same data, any key order, same hash", PromotionPlan.hash(a).equals(PromotionPlan.hash(b)));
		PromotionTest.check("array order counts", !PromotionPlan.hash(PromotionTest.JSON.readTree("[1,2]")).equals(PromotionPlan.hash(PromotionTest.JSON.readTree("[2,1]"))));
		PromotionTest.check("SHA-256 of {} in hex", "44136fa355b3678a1146ad16f7e8649e94fb4fc21fe77e8310c060f61caaff8a".equals(PromotionPlan.hash(PromotionTest.JSON.createObjectNode())));
		PromotionTest.check("document: JSON text parsed", PromotionPlan.document("{\"tabs\":[]}").isObject());
		PromotionTest.check("document: not JSON kept as text", "not { json".equals(PromotionPlan.document("not { json").asText()));
		PromotionTest.check("stored text: text as it is, JSON compact", "abc".equals(PromotionPlan.storedText(PromotionTest.JSON.getNodeFactory().textNode("abc")))
			&& "{\"a\":1}".equals(PromotionPlan.storedText(PromotionTest.JSON.readTree("{ \"a\" : 1 }"))) && PromotionPlan.storedText(null) == null);
	}

	private static JsonNode page() throws Exception
	{
		return PromotionTest.JSON.readTree("{\"code\":\"home\",\"page\":{\"blocks\":{"
			+ "\"b1\":{\"type\":\"search\",\"ds\":\"Companies\",\"explorer\":12},"
			+ "\"b2\":{\"type\":\"suspects\",\"explorer\":\"7\",\"tile\":\"suspect\"},"
			+ "\"b3\":{\"type\":\"search\",\"explorer\":\"\"},"
			+ "\"b4\":{\"type\":\"records\",\"explorer\":12}},"
			+ "\"variants\":[{\"id\":\"v1\",\"blocks\":{\"b5\":{\"type\":\"search\",\"explorer\":99}}}]}}");
	}

	private static void references() throws Exception
	{
		final Map<Integer, String> ids = new HashMap<Integer, String>();
		ids.put(Integer.valueOf(12), "m|/root/Company|Companies");
		ids.put(Integer.valueOf(7), "m|/root/Company|Duplicates");
		final Set<String> keys = new LinkedHashSet<String>();
		final List<Integer> unknown = new ArrayList<Integer>();
		final JsonNode out = PromotionPlan.idsToKeys(PromotionTest.page(), ids::get, keys, unknown);
		final JsonNode blocks = out.path("page").path("blocks");
		PromotionTest.check("search block: id written by key", "m|/root/Company|Companies".equals(blocks.path("b1").path("explorer").path("explorerKey").asText()));
		PromotionTest.check("suspects block: text id written by key", "m|/root/Company|Duplicates".equals(blocks.path("b2").path("explorer").path("explorerKey").asText()));
		PromotionTest.check("no explorer stays empty", "".equals(blocks.path("b3").path("explorer").asText("x")));
		PromotionTest.check("another block type is not touched", blocks.path("b4").path("explorer").asInt() == 12);
		PromotionTest.check("variant block: an unknown id becomes empty", "".equals(out.path("page").path("variants").path(0).path("blocks").path("b5").path("explorer").asText("x")));
		PromotionTest.check("unknown ids listed", unknown.size() == 1 && unknown.get(0).intValue() == 99);
		PromotionTest.check("keys listed for dependsOn", keys.size() == 2 && keys.contains("m|/root/Company|Companies"));
		PromotionTest.check("the source is not changed", PromotionTest.page().path("page").path("blocks").path("b1").path("explorer").asInt() == 12);
		PromotionTest.check("explorerKeys reads the references", PromotionPlan.explorerKeys(out).equals(keys));

		final Map<String, Integer> target = new HashMap<String, Integer>();
		target.put("m|/root/Company|Companies", Integer.valueOf(41));
		final List<String> unresolved = new ArrayList<String>();
		final JsonNode back = PromotionPlan.keysToIds(out, target::get, unresolved);
		final JsonNode bb = back.path("page").path("blocks");
		PromotionTest.check("key resolved to the target's id", bb.path("b1").path("explorer").isInt() && bb.path("b1").path("explorer").asInt() == 41);
		PromotionTest.check("unresolved key becomes empty", "".equals(bb.path("b2").path("explorer").asText("x")) && unresolved.equals(java.util.Arrays.asList("m|/root/Company|Duplicates")));
		PromotionTest.check("other block untouched on the way back", bb.path("b4").path("explorer").asInt() == 12);
		final JsonNode dropped = PromotionPlan.dropRefs(out, k -> k.endsWith("Companies"));
		PromotionTest.check("dropRefs keeps a known key, empties the other", dropped.path("page").path("blocks").path("b1").path("explorer").has("explorerKey")
			&& "".equals(dropped.path("page").path("blocks").path("b2").path("explorer").asText("x")));
		PromotionTest.check("explorer id parsing", PromotionPlan.explorerId(PromotionTest.JSON.readTree("12")).intValue() == 12
			&& PromotionPlan.explorerId(PromotionTest.JSON.readTree("\"x1\"")) == null && PromotionPlan.explorerId(null) == null);
	}

	private static void dataspaces() throws Exception
	{
		final Map<String, String> map = PromotionPlan.dataspaceMap(PromotionTest.JSON.readTree("{\"BCompanies\":\"CompaniesProd\",\"Other\":\"\"}"));
		PromotionTest.check("dataspace map: B prefix dropped, empty target ignored", map.size() == 1 && "CompaniesProd".equals(map.get("Companies")));
		final Set<String> named = new HashSet<String>();
		final JsonNode out = PromotionPlan.mapDataspaces(PromotionTest.page(), map, named);
		PromotionTest.check("ds changed", "CompaniesProd".equals(out.path("page").path("blocks").path("b1").path("ds").asText()));
		PromotionTest.check("named dataspaces after the change", named.equals(new HashSet<String>(java.util.Arrays.asList("CompaniesProd"))));
		try
		{
			PromotionPlan.dataspaceMap(PromotionTest.JSON.readTree("[1]"));
			PromotionTest.check("dataspace map must be an object", false);
		}
		catch (final PromotionPlan.Refusal ex)
		{
			PromotionTest.check("dataspace map must be an object", "INVALID_REQUEST".equals(ex.type));
		}
	}

	/** A target held in memory. */
	private static final class FakeTarget implements PromotionPlan.Target
	{
		final Map<String, JsonNode> items = new HashMap<String, JsonNode>();
		final Set<String> ambiguous = new HashSet<String>();
		final Set<String> dataspaces = new HashSet<String>();
		boolean pages = true;
		String defaultPage;

		@Override
		public boolean has(final String pKind)
		{
			return !PromotionPlan.HOME_PAGE.equals(pKind) || this.pages;
		}

		@Override
		public PromotionPlan.Existing find(final String pKind, final String pKey)
		{
			if (this.ambiguous.contains(pKind + " " + pKey))
			{
				return new PromotionPlan.Existing(null, "several here");
			}
			final JsonNode data = this.items.get(pKind + " " + pKey);
			return data == null ? null : new PromotionPlan.Existing(data, null);
		}

		@Override
		public boolean explorerExists(final String pKey)
		{
			return this.items.containsKey(PromotionPlan.EXPLORER + " " + pKey);
		}

		@Override
		public int formRows(final String pModel, final String pTable)
		{
			int n = 0;
			for (final String k : this.items.keySet())
			{
				n += k.startsWith(PromotionPlan.FORM + " " + pModel + "|" + pTable) ? 1 : 0;
			}
			return n;
		}

		@Override
		public boolean dataspaceExists(final String pKey)
		{
			return this.dataspaces.contains(pKey);
		}

		@Override
		public String defaultHomePage()
		{
			return this.defaultPage;
		}
	}

	private static ObjectNode form(final String pModel, final String pTable, final String pLabel, final String pLayout) throws Exception
	{
		final ObjectNode d = PromotionTest.JSON.createObjectNode();
		d.put("model", pModel);
		d.put("table", pTable);
		d.put("label", pLabel);
		d.put("active", true);
		d.set("layout", PromotionTest.JSON.readTree(pLayout));
		return d;
	}

	private static ObjectNode item(final ArrayNode pItems, final String pKind, final String pKey, final JsonNode pData)
	{
		final ObjectNode i = pItems.addObject();
		i.put("kind", pKind);
		i.put("key", pKey);
		i.put("label", pKey);
		i.put("hash", PromotionPlan.hash(pData));
		i.set("data", pData);
		return i;
	}

	private static PromotionPlan.Decision decision(final PromotionPlan.Plan pPlan, final String pKind, final String pKey)
	{
		for (final PromotionPlan.Decision d : pPlan.decisions)
		{
			if (d.kind.equals(pKind) && d.key.equals(pKey))
			{
				return d;
			}
		}
		return null;
	}

	private static void namedDataspaces() throws Exception
	{
		final JsonNode page = PromotionTest.JSON.readTree("{\"code\":\"p\",\"label\":\"P\",\"page\":{\"blocks\":{"
			+ "\"a\":{\"type\":\"count\",\"ds\":\"BCompanies\"},\"b\":{\"type\":\"count\",\"ds\":\"\"}},"
			+ "\"variants\":[{\"roles\":[\"x\"],\"blocks\":{\"c\":{\"type\":\"list\",\"ds\":\"Geo\"},\"d\":{\"type\":\"list\",\"ds\":\"Companies\"}}}]}}");
		final java.util.Set<String> names = PromotionPlan.namedDataspaces(page);
		PromotionTest.check("named dataspaces: B prefix dropped, variants included, empty ds skipped, distinct",
			names.equals(new HashSet<String>(java.util.Arrays.asList("Companies", "Geo"))));
		PromotionTest.check("named dataspaces: the data is not changed", "BCompanies".equals(page.path("page").path("blocks").path("a").path("ds").asText()));

		final ObjectNode section = PromotionTest.JSON.createObjectNode();
		section.put("module", "ebx-layout-designer");
		section.put("contract", "1.0.0");
		PromotionTest.item(section.putArray("items"), "homePage", "p", page);
		final FakeTarget target = new FakeTarget();
		target.dataspaces.add("Geo");
		final ObjectNode options = PromotionTest.JSON.createObjectNode();
		options.putObject("dataspaces").put("Companies", "Geo");
		final JsonNode listed = PromotionPlan.plan(section, options, target).toJson().path("dataspaces");
		PromotionTest.check("plan JSON: names as written even when options change them",
			listed.size() == 2 && "Companies".equals(listed.path(0).path("name").asText()) && !listed.path(0).path("exists").asBoolean(true)
				&& "Geo".equals(listed.path(1).path("name").asText()) && listed.path(1).path("exists").asBoolean(false));

		final ObjectNode bare = PromotionTest.JSON.createObjectNode();
		bare.put("module", "ebx-layout-designer");
		bare.put("contract", "1.0.0");
		PromotionTest.item(bare.putArray("items"), "form", "urn:ebx:publication:X|/root/T", PromotionTest.form("urn:ebx:publication:X", "/root/T", null, "{}"));
		final JsonNode none = PromotionPlan.plan(bare, PromotionTest.JSON.createObjectNode(), target).toJson().path("dataspaces");
		PromotionTest.check("plan JSON: no dataspace named = an empty list", none.isArray() && none.size() == 0);
	}

	private static void plan() throws Exception
	{
		final String m = "urn:ebx:publication:Companies";
		final ObjectNode section = PromotionTest.JSON.createObjectNode();
		section.put("module", "ebx-layout-designer");
		section.put("contract", "1.0.0");
		final ArrayNode items = (section.putArray("items"));
		final ObjectNode same = PromotionTest.form(m, "/root/Same", null, "{\"tabs\":[1]}");
		final ObjectNode changed = PromotionTest.form(m, "/root/Changed", "Main", "{\"tabs\":[2]}");
		final ObjectNode fresh = PromotionTest.form(m, "/root/Fresh", null, "{\"tabs\":[]}");
		final ObjectNode second = PromotionTest.form(m, "/root/Same", "Light", "{\"tabs\":[3]}");
		final ObjectNode explorer = PromotionTest.form(m, "/root/Company", "Companies", "{\"cards\":{}}");
		final ObjectNode amb = PromotionTest.form(m, "/root/Amb", "X", "{}");
		PromotionTest.item(items, "form", m + "|/root/Same", same);
		PromotionTest.item(items, "form", m + "|/root/Changed", changed);
		PromotionTest.item(items, "form", m + "|/root/Fresh", fresh);
		PromotionTest.item(items, "form", m + "|/root/Same|Light", second);
		PromotionTest.item(items, "explorer", m + "|/root/Company|Companies", explorer);
		PromotionTest.item(items, "explorer", m + "|/root/Amb|X", amb);
		PromotionTest.item(items, "form", m + "|/root/Wrong", fresh);
		PromotionTest.item(items, "nope", "x", fresh);
		final JsonNode home = PromotionTest.JSON.readTree("{\"code\":\"home\",\"label\":\"Home\",\"isDefault\":true,\"editors\":null,\"page\":{\"blocks\":{"
			+ "\"b1\":{\"type\":\"search\",\"ds\":\"Dev\",\"explorer\":{\"explorerKey\":\"" + m + "|/root/Company|Companies\"}},"
			+ "\"b2\":{\"type\":\"suspects\",\"ds\":\"Gone\",\"explorer\":{\"explorerKey\":\"" + m + "|/root/Company|Elsewhere\"}}}}}");
		PromotionTest.item(items, "homePage", "home", home);

		final FakeTarget target = new FakeTarget();
		target.items.put("form " + m + "|/root/Same", same.deepCopy());
		final ObjectNode old = changed.deepCopy();
		old.set("layout", PromotionTest.JSON.readTree("{\"tabs\":[0]}"));
		target.items.put("form " + m + "|/root/Changed", old);
		target.ambiguous.add("explorer " + m + "|/root/Amb|X");
		target.dataspaces.add("Prod");
		target.defaultPage = "start";
		final ObjectNode options = PromotionTest.JSON.createObjectNode();
		options.putObject("dataspaces").put("Dev", "Prod");

		final PromotionPlan.Plan plan = PromotionPlan.plan(section, options, target);
		PromotionTest.check("plan: unchanged by hash", "unchanged".equals(PromotionTest.decision(plan, "form", m + "|/root/Same").action));
		PromotionTest.check("plan: updated", "updated".equals(PromotionTest.decision(plan, "form", m + "|/root/Changed").action));
		PromotionTest.check("plan: created", "created".equals(PromotionTest.decision(plan, "form", m + "|/root/Fresh").action));
		final PromotionPlan.Decision light = PromotionTest.decision(plan, "form", m + "|/root/Same|Light");
		PromotionTest.check("plan: a second layout of a table is created and said not shown", "created".equals(light.action) && light.note != null && light.note.contains("not shown"));
		PromotionTest.check("plan: ambiguous on the target is refused", "refused".equals(PromotionTest.decision(plan, "explorer", m + "|/root/Amb|X").action));
		PromotionTest.check("plan: key not matching the data is refused", "refused".equals(PromotionTest.decision(plan, "form", m + "|/root/Wrong").action));
		PromotionTest.check("plan: unknown kind is refused", "refused".equals(PromotionTest.decision(plan, "nope", "x").action));
		final PromotionPlan.Decision page = PromotionTest.decision(plan, "homePage", "home");
		PromotionTest.check("plan: home page created", "created".equals(page.action));
		final JsonNode blocks = page.data.path("page").path("blocks");
		PromotionTest.check("plan: reference to an explorer of the file kept", blocks.path("b1").path("explorer").has("explorerKey"));
		PromotionTest.check("plan: unresolvable reference emptied", "".equals(blocks.path("b2").path("explorer").asText("x")));
		PromotionTest.check("plan: dataspace changed by the options", "Prod".equals(blocks.path("b1").path("ds").asText()));
		final String warnings = plan.warnings.toString();
		PromotionTest.check("plan: warning for the unresolvable reference", warnings.contains("Elsewhere") && warnings.contains("its table instead"));
		PromotionTest.check("plan: warning for a dataspace missing here", warnings.contains("'Gone'"));
		PromotionTest.check("plan: warning for the default page", warnings.contains("home becomes the default page") && warnings.contains("start no longer is"));
		PromotionTest.check("plan: no error, something to write", plan.error == null && plan.writesAnything());
		final JsonNode json = plan.toJson();
		PromotionTest.check("plan JSON: items, warnings, secretsToEnter", json.path("items").size() == 9 && json.path("warnings").isArray()
			&& json.path("secretsToEnter").isArray() && !json.has("error") && "created".equals(json.path("items").path(2).path("action").asText()));

		// dataspaces named in the file, as written (before options.dataspaces), with whether each exists here
		final JsonNode named = json.path("dataspaces");
		PromotionTest.check("plan JSON: dataspaces listed as written, sorted, before the mapping",
			named.isArray() && named.size() == 2 && "Dev".equals(named.path(0).path("name").asText()) && "Gone".equals(named.path(1).path("name").asText()));
		PromotionTest.check("plan JSON: a dataspace missing here reads exists false",
			named.path(0).path("exists").isBoolean() && !named.path(0).path("exists").asBoolean() && !named.path(1).path("exists").asBoolean(true));
		PromotionTest.check("plan JSON: the mapped target is not listed", !named.toString().contains("Prod"));
		target.dataspaces.add("Dev");
		final JsonNode namedHere = PromotionPlan.plan(section, options, target).toJson().path("dataspaces");
		PromotionTest.check("plan JSON: a dataspace that exists here reads exists true",
			namedHere.path(0).path("exists").asBoolean(false) && "Dev".equals(namedHere.path(0).path("name").asText()) && !namedHere.path(1).path("exists").asBoolean(true));
		target.dataspaces.remove("Dev");

		options.put("keepExisting", true);
		final PromotionPlan.Plan keep = PromotionPlan.plan(section, options, target);
		PromotionTest.check("keepExisting: different one kept", "kept".equals(PromotionTest.decision(keep, "form", m + "|/root/Changed").action));
		PromotionTest.check("keepExisting: missing one still created", "created".equals(PromotionTest.decision(keep, "form", m + "|/root/Fresh").action));
		PromotionTest.check("keepExisting: unchanged stays unchanged", "unchanged".equals(PromotionTest.decision(keep, "form", m + "|/root/Same").action));

		// the result of a second check equals the first (deterministic)
		options.put("keepExisting", false);
		PromotionTest.check("plan is deterministic", PromotionPlan.plan(section, options, target).toJson().equals(json));

		// an unchanged target after an import: the page, once written, reads back unchanged
		target.items.put("homePage home", page.data.deepCopy());
		target.items.put("explorer " + m + "|/root/Company|Companies", explorer.deepCopy());
		final PromotionPlan.Plan again = PromotionPlan.plan(section, options, target);
		PromotionTest.check("after import: home page unchanged", "unchanged".equals(PromotionTest.decision(again, "homePage", "home").action));
		PromotionTest.check("after import: explorer unchanged", "unchanged".equals(PromotionTest.decision(again, "explorer", m + "|/root/Company|Companies").action));

		target.pages = false;
		PromotionTest.check("no home page table here: refused", "refused".equals(PromotionTest.decision(PromotionPlan.plan(section, options, target), "homePage", "home").action));
		target.pages = true;

		// two items with the same key: nothing at all is written
		PromotionTest.item(items, "form", m + "|/root/Fresh", fresh);
		final PromotionPlan.Plan twice = PromotionPlan.plan(section, options, target);
		PromotionTest.check("duplicate key: error, nothing written", twice.error != null && !twice.writesAnything() && twice.toJson().has("error"));

		// refusals of the whole request
		PromotionTest.refusal("not a section", () -> PromotionPlan.plan(PromotionTest.JSON.readTree("[]"), null, target), "INVALID_REQUEST");
		PromotionTest.refusal("another module's section", () -> PromotionPlan.plan(PromotionTest.JSON.readTree("{\"module\":\"ebx-connectors\",\"items\":[]}"), null, target),
			"INVALID_REQUEST");
		PromotionTest.refusal("another contract", () -> PromotionPlan.plan(
			PromotionTest.JSON.readTree("{\"module\":\"ebx-layout-designer\",\"contract\":\"2.0.0\",\"items\":[]}"), null, target), "INVALID_REQUEST");
		PromotionTest.refusal("keepExisting not a boolean", () -> PromotionPlan.plan(PromotionTest.JSON.readTree("{\"module\":\"ebx-layout-designer\",\"items\":[]}"),
			PromotionTest.JSON.readTree("{\"keepExisting\":\"yes\"}"), target), "INVALID_REQUEST");
		final PromotionPlan.Plan empty = PromotionPlan.plan(PromotionTest.JSON.readTree("{\"module\":\"ebx-layout-designer\",\"items\":[]}"), null, target);
		PromotionTest.check("empty section: nothing to write", !empty.writesAnything() && empty.decisions.isEmpty());

		// a hand-changed file is said so
		final ObjectNode tampered = PromotionTest.JSON.createObjectNode();
		tampered.put("module", "ebx-layout-designer");
		final ArrayNode ti = (tampered.putArray("items"));
		PromotionTest.item(ti, "form", m + "|/root/Fresh", fresh).put("hash", "00");
		PromotionTest.check("changed file: warning", PromotionPlan.plan(tampered, null, target).warnings.toString().contains("changed by hand"));

		// home page checks
		final ObjectNode bad = PromotionTest.JSON.createObjectNode();
		bad.put("module", "ebx-layout-designer");
		final ArrayNode bi = (bad.putArray("items"));
		PromotionTest.item(bi, "homePage", "a b", PromotionTest.JSON.readTree("{\"code\":\"a b\",\"page\":{}}"));
		PromotionTest.item(bi, "homePage", "x", PromotionTest.JSON.readTree("{\"code\":\"y\",\"page\":{}}"));
		final PromotionPlan.Plan badPlan = PromotionPlan.plan(bad, null, target);
		PromotionTest.check("home page: invalid code refused", "refused".equals(PromotionTest.decision(badPlan, "homePage", "a b").action));
		PromotionTest.check("home page: key not the code refused", "refused".equals(PromotionTest.decision(badPlan, "homePage", "x").action));
	}

	private interface Call
	{
		Object run() throws Exception;
	}

	private static void refusal(final String pName, final Call pCall, final String pType)
	{
		try
		{
			pCall.run();
			PromotionTest.check(pName, false);
		}
		catch (final PromotionPlan.Refusal ex)
		{
			PromotionTest.check(pName, pType.equals(ex.type) && ex.getMessage() != null && !ex.getMessage().isEmpty());
		}
		catch (final Exception ex)
		{
			PromotionTest.check(pName + " (" + ex + ")", false);
		}
	}

	private static Session session()
	{
		return (Session) Proxy.newProxyInstance(PromotionTest.class.getClassLoader(), new Class<?>[] { Session.class }, (p, method, args) -> {
			if ("toString".equals(method.getName()))
			{
				return "fake session";
			}
			throw new UnsupportedOperationException(method.getName());
		});
	}

	private static void envelope()
	{
		final PromotionProvider.Dispatcher echo = (session, method, params) -> {
			if ("export".equals(method))
			{
				throw new PromotionPlan.Refusal("FORBIDDEN", "administrators only");
			}
			if ("import".equals(method))
			{
				throw new IllegalStateException("boom\n\tat somewhere");
			}
			final ObjectNode out = PromotionTest.JSON.createObjectNode();
			out.put("method", method);
			out.set("params", params);
			return out;
		};
		final Session s = PromotionTest.session();
		final JsonNode ok = PromotionProvider.respond(s, "{\"method\":\"inventory\"}", echo);
		PromotionTest.check("envelope: result", "inventory".equals(ok.path("result").path("method").asText()) && ok.path("result").path("params").isObject() && !ok.has("error"));
		PromotionTest.error("envelope: not JSON", PromotionProvider.respond(s, "{nope", echo), "INVALID_REQUEST");
		PromotionTest.error("envelope: empty", PromotionProvider.respond(s, "", echo), "INVALID_REQUEST");
		PromotionTest.error("envelope: not an object", PromotionProvider.respond(s, "[1]", echo), "INVALID_REQUEST");
		PromotionTest.error("envelope: no method", PromotionProvider.respond(s, "{\"params\":{}}", echo), "INVALID_REQUEST");
		PromotionTest.error("envelope: unknown method", PromotionProvider.respond(s, "{\"method\":\"delete\"}", echo), "INVALID_REQUEST");
		PromotionTest.error("envelope: params not an object", PromotionProvider.respond(s, "{\"method\":\"check\",\"params\":[]}", echo), "INVALID_REQUEST");
		PromotionTest.error("envelope: no session", PromotionProvider.respond(null, "{\"method\":\"describe\"}", echo), "FORBIDDEN");
		PromotionTest.error("envelope: not a session", PromotionProvider.respond("me", "{\"method\":\"describe\"}", echo), "INVALID_REQUEST");
		PromotionTest.error("envelope: refusal of the operation", PromotionProvider.respond(s, "{\"method\":\"export\",\"params\":{}}", echo), "FORBIDDEN");
		final JsonNode internal = PromotionProvider.respond(s, "{\"method\":\"import\"}", echo);
		PromotionTest.error("envelope: unexpected failure", internal, "INTERNAL");
		PromotionTest.check("envelope: no stack in the message", !internal.path("error").path("message").asText().contains("at somewhere"));
		PromotionTest.check("envelope: only result or error", ok.size() == 1 && internal.size() == 1 && internal.path("error").size() == 2);
	}

	private static void error(final String pName, final JsonNode pAnswer, final String pType)
	{
		PromotionTest.check(pName, pType.equals(pAnswer.path("error").path("type").asText()) && pAnswer.path("error").path("message").asText().length() > 5
			&& !pAnswer.has("result"));
	}

	private static void mbean() throws Exception
	{
		final MBeanServer server = ManagementFactory.getPlatformMBeanServer();
		final ObjectName name = new ObjectName("com.on.ebx.promotion:type=Provider,module=ebx-layout-designer");
		PromotionTest.check("ObjectName of the contract", name.equals(new ObjectName(PromotionProvider.OBJECT_NAME)));
		PromotionProvider.register();
		PromotionProvider.register();
		PromotionTest.check("registered (twice: replaced)", server.isRegistered(name));
		PromotionTest.check("attribute Module", "ebx-layout-designer".equals(server.getAttribute(name, "Module")));
		PromotionTest.check("attribute ContractVersion", "1.0.0".equals(server.getAttribute(name, "ContractVersion")));
		final Object answer = server.invoke(name, "handle", new Object[] { null, "{\"method\":\"describe\"}" }, new String[] { Object.class.getName(), String.class.getName() });
		PromotionTest.check("handle by reflection, JDK types only", answer instanceof String && "FORBIDDEN".equals(PromotionTest.JSON.readTree((String) answer).path("error").path("type").asText()));
		PromotionProvider.unregister();
		PromotionProvider.unregister();
		PromotionTest.check("unregistered", !server.isRegistered(name));
		final String before = System.getProperty(PromotionProvider.ENABLED_PROPERTY);
		System.setProperty(PromotionProvider.ENABLED_PROPERTY, "false");
		PromotionTest.check("switched off by -Debx.layoutDesigner.promotion=false", !PromotionProvider.enabled());
		if (before == null)
		{
			System.clearProperty(PromotionProvider.ENABLED_PROPERTY);
		}
		else
		{
			System.setProperty(PromotionProvider.ENABLED_PROPERTY, before);
		}
		PromotionTest.check("on by default", before != null || PromotionProvider.enabled());
	}

	/** What the server side must keep: check plans without a procedure; personal tables are never named. */
	private static void sources() throws Exception
	{
		final String root = System.getProperty("layout.root", ".");
		final String service = new String(Files.readAllBytes(Paths.get(root, "ebx-layout-designer/src/main/java/com/on/ebx/layout/designer/PromotionService.java")),
			StandardCharsets.UTF_8);
		final int c = service.indexOf("case \"check\":");
		final int i = service.indexOf("case \"import\":");
		PromotionTest.check("check runs no procedure", c > 0 && i > c && !service.substring(c, i).contains("ProgrammaticService"));
		final int imp = service.indexOf("private JsonNode importSection");
		PromotionTest.check("import plans before entering the procedure", imp > 0 && service.indexOf("PromotionPlan.plan(", imp) < service.indexOf("ProgrammaticService", imp));
		PromotionTest.check("personal tables never named", !service.contains("USER_PREFS") && !service.contains("EXPLORER_FAVORITE") && !service.contains("USER_TABLE")
			&& !service.contains("READ_TABLE"));
		final String registration = new String(Files.readAllBytes(Paths.get(root, "ebx-layout-designer/src/main/java/com/on/ebx/layout/designer/LayoutDesignerRegistration.java")),
			StandardCharsets.UTF_8);
		PromotionTest.check("registered at startup, unregistered at shutdown", registration.contains("PromotionProvider.register()")
			&& registration.contains("PromotionProvider.unregister()") && registration.contains("PromotionProvider.enabled()"));
	}

	private static void check(final String pName, final boolean pOk)
	{
		PromotionTest.checks++;
		if (!pOk)
		{
			PromotionTest.failures++;
			System.out.println("FAILED: " + pName);
		}
	}
}
