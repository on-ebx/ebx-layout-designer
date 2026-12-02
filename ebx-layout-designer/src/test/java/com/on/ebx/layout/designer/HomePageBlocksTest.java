package com.on.ebx.layout.designer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.on.ebx.layout.runtime.HomeComponent;
import com.on.ebx.layout.runtime.HomeComponents;
import com.orchestranetworks.service.Session;

/**
 * The home page blocks of 1.32.0 other than "My tasks", without a server: the due block's XPath, the chart's groups and
 * months, coordinates of the map, the Match and Merge dataset of the suspects block, other modules' blocks, the MCP checks
 * of their settings and the page script. Run by tools/test.sh (-Dlayout.root = the repository).
 */
public final class HomePageBlocksTest
{
	private static final ObjectMapper JSON = new ObjectMapper();
	private static int failures;

	public static void main(final String[] pArgs) throws Exception
	{
		final LocalDate today = LocalDate.of(2026, 12, 1);
		HomePageBlocksTest.check("due: a date in the next 30 days, late ones included",
			"osd:is-not-null(./due) and date-less-than(./due, '2027-01-01')".equals(HomePageBlocks.duePredicate("./due", false, today, 30, true, "")));
		HomePageBlocksTest.check("due: late ones left out, a date and time field, the block's own filter kept",
			"(osd:is-not-null(./at) and date-less-than(./at, '2026-12-09T00:00:00') and not(date-less-than(./at, '2026-12-01T00:00:00'))) and (./status='OPEN')"
				.equals(HomePageBlocks.duePredicate("./at", true, today, 7, false, " ./status='OPEN' ")));
		HomePageBlocksTest.check("due: today only",
			"osd:is-not-null(./d) and date-less-than(./d, '2026-12-02') and not(date-less-than(./d, '2026-12-01'))".equals(HomePageBlocks.duePredicate("./d", false, today, 0, false, null)));
		HomePageBlocksTest.check("late: before today",
			"osd:is-not-null(./d) and date-less-than(./d, '2026-12-01')".equals(HomePageBlocks.latePredicate("./d", false, today, "")));

		final Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
		counts.put("B", 5);
		counts.put("A", 5);
		counts.put("C", 9);
		counts.put("D", 1);
		counts.put("E", 2);
		final List<Object[]> top = HomePageBlocks.top(counts, 3);
		HomePageBlocksTest.check("chart: the largest first, ties by name, the rest as others",
			top.size() == 4 && "C".equals(top.get(0)[0]) && "A".equals(top.get(1)[0]) && "B".equals(top.get(2)[0]) && top.get(3)[0] == null
				&& ((Integer) top.get(3)[1]).intValue() == 3);
		HomePageBlocksTest.check("chart: no others when every value fits", HomePageBlocks.top(counts, 10).size() == 5);
		HomePageBlocksTest.check("chart by month: oldest first, ending with the given month, across a year",
			"[2026-11, 2026-12, 2027-01]".equals(HomePageBlocks.months(YearMonth.of(2027, 1), 3).toString()));

		HomePageBlocksTest.check("chart by month: ends this month for past dates, follows later dates, never leaves this month out",
			YearMonth.of(2026, 12).equals(HomePageBlocks.windowEnd(YearMonth.of(2026, 12), YearMonth.of(2026, 3), 12))
				&& YearMonth.of(2027, 10).equals(HomePageBlocks.windowEnd(YearMonth.of(2026, 12), YearMonth.of(2027, 10), 12))
				&& YearMonth.of(2027, 2).equals(HomePageBlocks.windowEnd(YearMonth.of(2026, 12), YearMonth.of(2029, 1), 3))
				&& YearMonth.of(2026, 12).equals(HomePageBlocks.windowEnd(YearMonth.of(2026, 12), null, 12)));
		HomePageBlocksTest.check("map: a number, a text with a comma, out of range, not a number",
			HomePageBlocks.coordinate(Double.valueOf(48.1), 90).doubleValue() == 48.1 && HomePageBlocks.coordinate("-71,7", 180).doubleValue() == -71.7
				&& HomePageBlocks.coordinate(Integer.valueOf(95), 90) == null && HomePageBlocks.coordinate("north", 90) == null && HomePageBlocks.coordinate(null, 90) == null);
		HomePageBlocksTest.check("suspects: the metadata dataset of a matched table",
			"Suppliers_Supplier_MDS".equals(HomePageBlocks.metadataDataset("Suppliers", "/root/Supplier")));
		final java.util.Set<String> v63 = new java.util.HashSet<String>(java.util.Arrays.asList("/root/Suspected", "/root/MatchingResult", "/root/RecordMetadata"));
		final java.util.Set<String> v62 = new java.util.HashSet<String>(java.util.Arrays.asList("/root/MatchingResult", "/root/RecordMetadata"));
		HomePageBlocksTest.check("suspects: Suspected on 6.3 (every row), MatchingResult with lastResult = 1 before, none without either",
			"/root/Suspected".equals(HomePageBlocks.suspectTable(v63::contains)) && HomePageBlocks.suspectPredicate("/root/Suspected") == null
				&& "/root/MatchingResult".equals(HomePageBlocks.suspectTable(v62::contains))
				&& "./lastResult = 1".equals(HomePageBlocks.suspectPredicate("/root/MatchingResult"))
				&& HomePageBlocks.suspectTable(p -> false) == null);
		final com.fasterxml.jackson.databind.JsonNode tiles = HomePageBlocks.explorerTiles(HomePageBlocksTest.JSON.readTree(
			"{\"variants\":[{\"layout\":{\"tiles\":[{\"id\":\"all\",\"label\":{\"en-US\":\"companies\",\"fr-FR\":\"soci\u00e9t\u00e9s\"}},"
				+ "{\"id\":\"suspect\",\"label\":{\"en-US\":\"duplicate suspects\"}},{\"id\":\"x\"}]}},"
				+ "{\"layout\":{\"tiles\":[{\"id\":\"suspect\",\"label\":{\"en-US\":\"again\"}},{\"id\":\"\"}]}}]}"), java.util.Locale.forLanguageTag("fr-FR"));
		HomePageBlocksTest.check("suspects: the tiles of an explorer, each once, labelled in the locale, else en-US, else the id",
			tiles.size() == 3 && "soci\u00e9t\u00e9s".equals(tiles.get(0).path("l").asText()) && "duplicate suspects".equals(tiles.get(1).path("l").asText())
				&& "x".equals(tiles.get(2).path("l").asText()));
		HomePageBlocksTest.check("a setting between bounds, else its default",
			HomePageBlocks.clamp(HomePageBlocksTest.JSON.readTree("{\"days\":9999}"), "days", 1, 366, 7) == 366
				&& HomePageBlocks.clamp(HomePageBlocksTest.JSON.readTree("{}"), "days", 1, 366, 7) == 7);

		// blocks of other modules
		HomePageBlocksTest.check("ext:<name> is another module's block", HomePageExt.is("ext:crm.pipeline") && "crm.pipeline".equals(HomePageExt.name("ext:crm.pipeline"))
			&& !HomePageExt.is("ext:") && !HomePageExt.is("records"));
		final int[] calls = { 0 };
		HomeComponents.register("test.hello", new HomeComponent()
		{
			@Override
			public String getLabel(final Locale pLocale)
			{
				return "Hello";
			}

			@Override
			public String render(final Session pSession, final JsonNode pBlock, final Locale pLocale)
			{
				calls[0]++;
				return "<p>hello " + pBlock.path("who").asText() + "</p>";
			}

			@Override
			public String designerSpec()
			{
				return "{\"def\":{\"who\":\"world\"},\"spec\":[{\"k\":\"text\",\"p\":\"who\",\"l\":[\"Qui\",\"Who\"]}]}";
			}

			@Override
			public int cacheSeconds()
			{
				return 0;
			}
		});
		final JsonNode palette = HomePageExt.palette(Locale.ENGLISH);
		HomePageBlocksTest.check("the builder's palette lists a registered block with its settings",
			palette.size() >= 1 && "test.hello".equals(palette.get(0).path("n").asText()) && "Hello".equals(palette.get(0).path("l").asText())
				&& "world".equals(palette.get(0).path("spec").path("def").path("who").asText()));
		final JsonNode drawn = HomePageExt.read(null, HomePageBlocksTest.JSON.readTree("{\"type\":\"ext:test.hello\",\"who\":\"Ana\"}"), "ext:test.hello", Locale.ENGLISH);
		HomePageBlocksTest.check("a registered block is drawn with the block's settings", "<p>hello Ana</p>".equals(drawn.path("html").asText()) && calls[0] == 1);
		HomePageBlocksTest.check("a block nobody offers says so",
			HomePageExt.read(null, HomePageBlocksTest.JSON.readTree("{}"), "ext:gone", Locale.ENGLISH).path("missing").asBoolean());

		// the MCP checks (no repository: tables are not looked up)
		final HomePageMcp mcp = new HomePageMcp(null, null, null, null);
		final StringBuilder err = new StringBuilder();
		final StringBuilder warn = new StringBuilder();
		for (final LayoutMcpTools.Finding f : mcp.check(HomePageBlocksTest.JSON.readTree("{\"rows\":[{\"c\":[[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\",\"i\"]]}],\"blocks\":{"
			+ "\"a\":{\"type\":\"due\"},"
			+ "\"b\":{\"type\":\"chart\",\"by\":\"week\"},"
			+ "\"c\":{\"type\":\"chart\"},"
			+ "\"d\":{\"type\":\"map\",\"lat\":\"/lat\"},"
			+ "\"e\":{\"type\":\"recent\",\"what\":\"deleted\",\"who\":\"me\"},"
			+ "\"f\":{\"type\":\"launch\",\"style\":\"grid\"},"
			+ "\"g\":{\"type\":\"search\",\"explorer\":\"twelve\"},"
			+ "\"h\":{\"type\":\"ext:test.hello\"},"
			+ "\"i\":{\"type\":\"ext:nobody.here\"}}}")))
		{
			(f.error ? err : warn).append(f.where).append(": ").append(f.text).append('\n');
		}
		final String e = err.toString();
		final String w = warn.toString();
		HomePageBlocksTest.check("the data blocks need a table", e.contains("blocks.a: ds, dataset and table are needed") && e.contains("blocks.d: ds, dataset and table are needed"));
		HomePageBlocksTest.check("due needs its date field", e.contains("blocks.a.field: the date field"));
		HomePageBlocksTest.check("chart: by value or month, a field to count by", e.contains("blocks.b.by: value or month") && e.contains("blocks.c.field: the field to count by"));
		HomePageBlocksTest.check("map needs both coordinates", e.contains("blocks.d.lng: the longitude field") && !e.contains("blocks.d.lat:"));
		HomePageBlocksTest.check("recent: what and who", e.contains("blocks.e.what") && !e.contains("blocks.e.who"));
		HomePageBlocksTest.check("launch: its style", e.contains("blocks.f.style"));
		HomePageBlocksTest.check("search: an explorer is a number", e.contains("blocks.g.explorer"));
		HomePageBlocksTest.check("another module's block: accepted, a warning when no module offers it",
			!e.contains("blocks.h") && !e.contains("blocks.i") && w.contains("blocks.i.type: no running module offers") && !w.contains("blocks.h."));
		HomeComponents.unregister("test.hello");

		// the page script
		final String root = System.getProperty("layout.root", ".");
		final String js = new String(Files.readAllBytes(Paths.get(root + "/ebx-layout-designer/src/main/webapp/www/homepage.js")), StandardCharsets.UTF_8);
		for (final String type : new String[] { "launch", "recent", "due", "chart", "suspects", "map" })
		{
			HomePageBlocksTest.check("the " + type + " block is in the palette's EBX data group", js.contains("  " + type + ":{g:'gData'"));
		}
		HomePageBlocksTest.check("the search block is in the navigation group", js.contains("  search:{g:'gNav'"));
		HomePageBlocksTest.check("a launch asks first, then posts", js.contains("window.confirm(c('lConfirm'") && js.contains("submit('launch', {target:ln.dataset.launch})"));
		HomePageBlocksTest.check("the first task of a launched request is opened", js.contains("if (B.launched) setTimeout("));
		HomePageBlocksTest.check("the search opens the explorer with the text, or the table with a full-text search",
			js.contains("sessionStorage.setItem('ldx:'") && js.contains("osd:search('', '\" + q.replace(/'/g, \"''\")"));
		HomePageBlocksTest.check("Enter in the search box does not submit EBX's form", js.contains("if (e.key === 'Enter'){ e.preventDefault(); e.stopPropagation();"));
		HomePageBlocksTest.check("the map draws OpenStreetMap tiles and credits them", js.contains("https://tile.openstreetmap.org/") && js.contains("openstreetmap.org/copyright"));
		HomePageBlocksTest.check("other modules' blocks: their own group, a generic drawing in view", js.contains("'gExt'") && js.contains("const EXT_GENERIC"));

		if (HomePageBlocksTest.failures > 0)
		{
			System.out.println(HomePageBlocksTest.failures + " check(s) failed");
			System.exit(1);
		}
		System.out.println("HomePageBlocksTest: all checks passed");
	}

	private static void check(final String pWhat, final boolean pOk)
	{
		System.out.println((pOk ? "ok   " : "FAIL ") + pWhat);
		if (!pOk)
		{
			HomePageBlocksTest.failures++;
		}
	}
}
