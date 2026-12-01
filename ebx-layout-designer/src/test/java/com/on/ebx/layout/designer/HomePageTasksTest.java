package com.on.ebx.layout.designer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The "My tasks" block of a home page (1.32.0), without a server: which work items it keeps (taken by me, offered to my roles,
 * some workflows only), in which order, what it counts, and what the MCP checks say of its settings. Run by tools/test.sh
 * (-Dlayout.root = the repository).
 */
public final class HomePageTasksTest
{
	private static final ObjectMapper JSON = new ObjectMapper();
	private static int failures;

	public static void main(final String[] pArgs) throws Exception
	{
		final List<HomePageTasks.Item> items = new ArrayList<HomePageTasks.Item>();
		items.add(new HomePageTasks.Item("[a]", "Supplier", "offered", 3_000L, false));
		items.add(new HomePageTasks.Item("[b]", "Supplier", "allocated", 1_000L, false));
		items.add(new HomePageTasks.Item("[c]", "Product", "started", 2_000L, true));
		items.add(new HomePageTasks.Item("[d]", "Product", "offered", 4_000L, false));
		items.add(new HomePageTasks.Item("[e]", "Customer", "offered", 500L, true));

		JsonNode d = HomePageTasks.shape(items, HomePageTasksTest.JSON.readTree("{}"), false);
		HomePageTasksTest.check("every task by default: total, taken by me, offered, late",
			d.path("total").asInt() == 5 && d.path("mine").asInt() == 2 && d.path("offered").asInt() == 3 && d.path("late").asInt() == 2);
		HomePageTasksTest.check("late first, then the oldest", "[e],[c],[b],[a],[d]".equals(HomePageTasksTest.keys(d)));
		HomePageTasksTest.check("six rows at most by default, every field a row needs",
			d.path("rows").size() == 5 && "Supplier".equals(d.path("rows").get(2).path("pub").asText()) && "allocated".equals(d.path("rows").get(2).path("st").asText())
				&& d.path("rows").get(0).path("late").asBoolean() && !d.path("rows").get(2).has("late"));

		d = HomePageTasks.shape(items, HomePageTasksTest.JSON.readTree("{\"sort\":\"newest\"}"), false);
		HomePageTasksTest.check("newest first: still late first", "[c],[e],[d],[a],[b]".equals(HomePageTasksTest.keys(d)));

		d = HomePageTasks.shape(items, HomePageTasksTest.JSON.readTree("{\"show\":\"mine\"}"), false);
		HomePageTasksTest.check("taken by me: allocated and started only", "[c],[b]".equals(HomePageTasksTest.keys(d)) && d.path("offered").asInt() == 0 && d.path("total").asInt() == 2);
		d = HomePageTasks.shape(items, HomePageTasksTest.JSON.readTree("{\"show\":\"offered\"}"), false);
		HomePageTasksTest.check("offered to my roles: offered only", "[e],[a],[d]".equals(HomePageTasksTest.keys(d)) && d.path("mine").asInt() == 0);

		d = HomePageTasks.shape(items, HomePageTasksTest.JSON.readTree("{\"pubs\":[\"Supplier\",\" Product \"]}"), false);
		HomePageTasksTest.check("some workflows only, names trimmed", "[c],[b],[a],[d]".equals(HomePageTasksTest.keys(d)) && d.path("total").asInt() == 4 && d.path("late").asInt() == 1);
		d = HomePageTasks.shape(items, HomePageTasksTest.JSON.readTree("{\"pubs\":[\"Nothing\"]}"), false);
		HomePageTasksTest.check("a workflow nobody has: nothing, counted zero", d.path("total").asInt() == 0 && d.path("rows").size() == 0);

		d = HomePageTasks.shape(items, HomePageTasksTest.JSON.readTree("{\"max\":2}"), true);
		HomePageTasksTest.check("rows bounded, total not; a cut reading says so", d.path("rows").size() == 2 && d.path("total").asInt() == 5 && d.path("cut").asBoolean());
		HomePageTasksTest.check("max between 1 and 50", HomePageTasks.max(HomePageTasksTest.JSON.readTree("{\"max\":500}")) == 50
			&& HomePageTasks.max(HomePageTasksTest.JSON.readTree("{\"max\":-3}")) == HomePageTasks.DEFAULT_ROWS && HomePageTasks.max(HomePageTasksTest.JSON.readTree("{}")) == 6);
		HomePageTasksTest.check("an unknown show is all", "all".equals(HomePageTasks.show(HomePageTasksTest.JSON.readTree("{\"show\":\"x\"}"))));
		HomePageTasksTest.check("a work item key becomes a bracketed predicate", "[./a='1']".equals(HomePageTasks.predicate("./a='1'"))
			&& "[./a='1']".equals(HomePageTasks.predicate("[./a='1']")) && "".equals(HomePageTasks.predicate(null)));

		// the MCP checks, offline (no repository: publication names are not looked up)
		final HomePageMcp mcp = new HomePageMcp(null, null, null, null);
		final StringBuilder err = new StringBuilder();
		final StringBuilder warn = new StringBuilder();
		for (final LayoutMcpTools.Finding f : mcp.check(HomePageTasksTest.JSON.readTree("{\"rows\":[{\"c\":[[\"t\",\"u\",\"v\"]]}],\"blocks\":{"
			+ "\"t\":{\"type\":\"tasks\"},"
			+ "\"u\":{\"type\":\"tasks\",\"show\":\"everyone\",\"sort\":\"random\",\"max\":99,\"pubs\":\"Supplier\"},"
			+ "\"v\":{\"type\":\"tasks\",\"show\":\"mine\",\"pubs\":[\"Supplier\",\"\"]}}}")))
		{
			(f.error ? err : warn).append(f.where).append(": ").append(f.text).append('\n');
		}
		final String e = err.toString();
		HomePageTasksTest.check("a tasks block needs no table", !e.contains("blocks.t"));
		HomePageTasksTest.check("its settings are checked", e.contains("blocks.u.show: all, mine or offered") && e.contains("blocks.u.sort: oldest or newest")
			&& e.contains("blocks.u.max: a number from 1 to 50") && e.contains("blocks.u.pubs: a list of workflow publication names"));
		HomePageTasksTest.check("an empty publication name is an error", e.contains("blocks.v.pubs[1]: a publication name") && !e.contains("blocks.v.pubs[0]"));

		// the page script: the component, its link to the inbox, the time it waited
		final String root = System.getProperty("layout.root", ".");
		final String js = new String(Files.readAllBytes(Paths.get(root + "/ebx-layout-designer/src/main/webapp/www/homepage.js")), StandardCharsets.UTF_8);
		HomePageTasksTest.check("the component is in the palette's EBX data group", js.contains("tasks:{g:'gData'") && js.contains("noSrc:true"));
		HomePageTasksTest.check("a task offered to my roles is shown in the inbox, one of mine is opened",
			js.contains("'&startWorkItem=' + (r.st === 'offered' ? 'false' : 'true')") && js.contains("'&perspectiveName=' + encodeURIComponent(key) + '&scope=full'"));
		HomePageTasksTest.check("its data is read again with the others", js.contains("const DATA_T = new Set(['records', 'quality', 'tasks'") && js.contains("return (isData(b.type) ||"));

		if (HomePageTasksTest.failures > 0)
		{
			System.out.println(HomePageTasksTest.failures + " check(s) failed");
			System.exit(1);
		}
		System.out.println("HomePageTasksTest: all checks passed");
	}

	private static String keys(final JsonNode pData)
	{
		final StringBuilder s = new StringBuilder();
		for (final JsonNode r : pData.path("rows"))
		{
			s.append(s.length() == 0 ? "" : ",").append(r.path("k").asText());
		}
		return s.toString();
	}

	private static void check(final String pWhat, final boolean pOk)
	{
		System.out.println((pOk ? "ok   " : "FAIL ") + pWhat);
		if (!pOk)
		{
			HomePageTasksTest.failures++;
		}
	}
}
