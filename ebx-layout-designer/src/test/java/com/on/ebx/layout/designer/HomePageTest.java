package com.on.ebx.layout.designer;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orchestranetworks.service.Profile;
import com.orchestranetworks.service.Session;

/**
 * Home pages, without a server: which version of a page a user gets (standard, the variant of one of their roles),
 * which blocks are taken out for them, who may post what, and what the short cache of the data keeps. Run by
 * tools/test.sh (-Dlayout.root = the repository).
 */
public final class HomePageTest
{
	private static final ObjectMapper JSON = new ObjectMapper();
	private static int failures;

	public static void main(final String[] pArgs) throws Exception
	{
		final Session admin = HomePageTest.session(true);
		final Session sales = HomePageTest.session(false, "Sales");
		final Session finance = HomePageTest.session(false, "Finance");
		final Session nobody = HomePageTest.session(false);
		HomePageTest.reportTally();

		// the page an administrator sets up: a standard version, a variant for a role, a block for one role only
		final JsonNode page = HomePageTest.JSON.readTree("{\"v\":1,\"personal\":true,"
			+ "\"rows\":[{\"id\":\"r1\",\"c\":[[\"a\"]]},{\"id\":\"r2\",\"c\":[[\"f\"]]}],"
			+ "\"blocks\":{\"a\":{\"type\":\"text\"},\"f\":{\"type\":\"text\",\"roles\":[\"Finance\"]}},"
			+ "\"variants\":[{\"id\":\"v1\",\"roles\":[\"Sales\"],\"rows\":[{\"id\":\"s1\",\"c\":[[\"s\"]]}],\"blocks\":{\"s\":{\"type\":\"text\"}}}]}");

		HomePageTest.check("a user of the variant's role gets the variant", "v1".equals(HomePageStore.variantFor(page, sales).path("id").asText()));
		HomePageTest.check("the variant carries its own blocks", HomePageStore.variantFor(page, sales).path("blocks").has("s"));
		HomePageTest.check("another user gets the standard page", "std".equals(HomePageStore.variantFor(page, nobody).path("id").asText()));
		HomePageTest.check("an administrator without the role gets the standard page", "std".equals(HomePageStore.variantFor(page, admin).path("id").asText()));
		HomePageTest.check("the version a user gets holds no other variant", !HomePageStore.variantFor(page, sales).has("variants"));

		final ObjectNode forNobody = HomePageStore.variantFor(page, nobody);
		HomePageStore.stripHidden(forNobody, nobody);
		HomePageTest.check("a block for one role is taken out for the others", !forNobody.path("blocks").has("f") && forNobody.path("blocks").has("a"));
		HomePageTest.check("the row it left empty goes with it", forNobody.path("rows").size() == 1);
		final ObjectNode forFinance = HomePageStore.variantFor(page, finance);
		HomePageStore.stripHidden(forFinance, finance);
		HomePageTest.check("the block stays for its role", forFinance.path("blocks").has("f") && forFinance.path("rows").size() == 2);
		HomePageTest.check("the roles the page names", HomePageStore.rolesOf(page).containsAll(Arrays.asList("Sales", "Finance")));

		HomePageTest.check("a page that says so lets users keep their own version", HomePageStore.personalAllowed(page));
		HomePageTest.check("a page that does not say so does not", !HomePageStore.personalAllowed(HomePageTest.JSON.readTree("{\"v\":1}")));
		HomePageTest.check("no page: no personal version", !HomePageStore.personalAllowed(null));
		HomePageTest.check("an administrator edits any page, also before the first one exists", HomePageStore.canEdit(admin, null) && HomePageStore.canManage(admin));
		HomePageTest.check("another user neither edits nor manages", !HomePageStore.canEdit(nobody, null) && !HomePageStore.canManage(nobody));
		HomePageTest.check("role names: everyone, administrator, a role", HomePageStore.hasRole(nobody, "everyone") && !HomePageStore.hasRole(nobody, "administrator")
			&& HomePageStore.hasRole(admin, "administrator") && HomePageStore.hasRole(sales, "Sales") && !HomePageStore.hasRole(sales, "Finance") && !HomePageStore.hasRole(sales, " "));

		// the short cache of what a page read
		HomePageCache.clear();
		HomePageCache.put("k", 10L, 1_000L, 60_000L, "value");
		HomePageTest.check("kept: same table state, young enough", "value".equals(HomePageCache.get("k", 10L, 30_000L, 60_000L)));
		HomePageTest.check("the table changed: not given back", HomePageCache.get("k", 11L, 30_000L, 60_000L) == null);
		HomePageTest.check("and forgotten", HomePageCache.size() == 0);
		HomePageCache.put("k", 10L, 1_000L, 60_000L, "value");
		HomePageTest.check("too old: not given back", HomePageCache.get("k", 10L, 61_000L, 60_000L) == null);
		HomePageCache.put("k", 10L, 1_000L, 0L, "value");
		HomePageTest.check("a maximum age of 0 keeps nothing", HomePageCache.size() == 0 && HomePageCache.get("k", 10L, 1_000L, 0L) == null);
		for (int i = 0; i < HomePageCache.MAX_ENTRIES + 50; i++)
		{
			HomePageCache.put("k" + i, 1L, 1_000L, 60_000L, "v");
		}
		HomePageTest.check("the cache is bounded", HomePageCache.size() <= HomePageCache.MAX_ENTRIES);
		HomePageCache.clear();
		HomePageTest.check("default: one minute", HomePageCache.maxAgeMillis(null) == 60_000L && HomePageCache.maxAgeMillis(" ") == 60_000L);
		HomePageTest.check("the property in seconds", HomePageCache.maxAgeMillis("10") == 10_000L);
		HomePageTest.check("0, a negative number, not a number: nothing kept",
			HomePageCache.maxAgeMillis("0") == 0L && HomePageCache.maxAgeMillis("-5") == 0L && HomePageCache.maxAgeMillis("abc") == 0L);
		HomePageTest.check("one hour at most", HomePageCache.maxAgeMillis("99999") == 3_600_000L);

		// several requests asking for the same thing at the same time: one computes, the others wait for its answer
		HomePageCache.clear();
		final java.util.concurrent.atomic.AtomicInteger loads = new java.util.concurrent.atomic.AtomicInteger();
		final java.util.function.Supplier<Object> slow = () -> {
			loads.incrementAndGet();
			try
			{
				Thread.sleep(300);
			}
			catch (final InterruptedException ex)
			{
				Thread.currentThread().interrupt();
			}
			return "answer";
		};
		HomePageTest.check("twenty at once, cache on: one computation", HomePageTest.together(20, () -> HomePageCache.compute("f", 1L, 1_000L, 60_000L, slow), "answer") && loads.get() == 1);
		HomePageTest.check("then served from the cache", "answer".equals(HomePageCache.compute("f", 1L, 2_000L, 60_000L, slow)) && loads.get() == 1);
		HomePageTest.check("another state of the table computes again", "answer".equals(HomePageCache.compute("f", 2L, 2_000L, 60_000L, slow)) && loads.get() == 2);
		loads.set(0);
		HomePageTest.check("twenty at once, nothing kept (age 0): still one computation", HomePageTest.together(20, () -> HomePageCache.compute("g", 1L, 1_000L, 0L, slow), "answer") && loads.get() == 1);
		HomePageTest.check("and the next one computes again", "answer".equals(HomePageCache.compute("g", 1L, 2_000L, 0L, slow)) && loads.get() == 2 && HomePageCache.size() == 1);
		final java.util.concurrent.atomic.AtomicInteger failures2 = new java.util.concurrent.atomic.AtomicInteger();
		final java.util.function.Supplier<Object> broken = () -> {
			failures2.incrementAndGet();
			try
			{
				Thread.sleep(200);
			}
			catch (final InterruptedException ex)
			{
				Thread.currentThread().interrupt();
			}
			throw new IllegalArgumentException("denied");
		};
		HomePageTest.check("a computation that fails fails for those who waited, with its own message, once",
			HomePageTest.together(10, () -> {
				try
				{
					return HomePageCache.compute("h", 1L, 1_000L, 60_000L, broken);
				}
				catch (final IllegalArgumentException ex)
				{
					return ex.getMessage();
				}
			}, "denied") && failures2.get() == 1);
		HomePageTest.check("a failure is not kept, and no computation is left under way", HomePageCache.get("h", 1L, 1_000L, 60_000L) == null && HomePageCache.flights() == 0);
		HomePageCache.clear();

		// the home pages' own pool
		HomePageTest.check("pool size: half the processors, between 2 and 4", HomePagePool.size(null, 8) == 4 && HomePagePool.size(null, 2) == 2 && HomePagePool.size(null, 32) == 4
			&& HomePagePool.size("", 6) == 3);
		HomePageTest.check("pool size: the property wins, 1 means one after the other, nonsense means the default",
			HomePagePool.size("6", 8) == 6 && HomePagePool.size("1", 8) == 1 && HomePagePool.size("0", 8) == 4 && HomePagePool.size("x", 8) == 4 && HomePagePool.size("99", 8) == 32);
		final java.util.List<java.util.concurrent.Callable<String>> named = new java.util.ArrayList<java.util.concurrent.Callable<String>>();
		final java.util.concurrent.CountDownLatch met = new java.util.concurrent.CountDownLatch(2);
		for (int i = 0; i < 6; i++)
		{
			final int k = i;
			named.add(() -> {
				met.countDown();
				met.await(5, java.util.concurrent.TimeUnit.SECONDS);
				return k + ":" + Thread.currentThread().getName();
			});
		}
		final java.util.List<String> got = HomePagePool.all(named);
		boolean inOrder = got.size() == 6;
		boolean onPool = true;
		for (int i = 0; i < got.size(); i++)
		{
			inOrder &= got.get(i).startsWith(i + ":");
			onPool &= got.get(i).contains("layout-designer-homepage-");
		}
		HomePageTest.check("the blocks run at the same time on the pool's threads, answers in the order asked", inOrder && onPool && met.getCount() == 0);
		final java.util.List<java.util.concurrent.Callable<Integer>> outer = new java.util.ArrayList<java.util.concurrent.Callable<Integer>>();
		for (int i = 0; i < 12; i++)
		{
			outer.add(() -> {
				final java.util.List<java.util.concurrent.Callable<Integer>> inner = new java.util.ArrayList<java.util.concurrent.Callable<Integer>>();
				for (int j = 0; j < 5; j++)
				{
					inner.add(() -> Integer.valueOf(1));
				}
				int n = 0;
				for (final Integer x : HomePagePool.all(inner))
				{
					n += x.intValue();
				}
				return Integer.valueOf(n);
			});
		}
		int nested = 0;
		for (final Integer x : HomePagePool.all(outer))
		{
			nested += x.intValue();
		}
		HomePageTest.check("a block with parts of its own runs them on the same pool without waiting for itself", nested == 60);
		HomePagePool.shutdown();
		final java.util.List<String> after = HomePagePool.all(named.subList(0, 2));
		HomePageTest.check("a stopped pool: the request reads the blocks itself", HomePagePool.threads() == 0 && after.size() == 2 && !after.get(0).contains("layout-designer-homepage-") && !after.get(1).contains("layout-designer-homepage-"));

		// what the sources must keep doing
		final String root = System.getProperty("layout.root", ".");
		final String base = root + "/ebx-layout-designer/src/main/java/com/on/ebx/layout/designer/";
		final String service = new String(Files.readAllBytes(Paths.get(base + "HomePageUserService.java")), StandardCharsets.UTF_8);
		final String data = new String(Files.readAllBytes(Paths.get(base + "HomePageData.java")), StandardCharsets.UTF_8);
		HomePageTest.check("the post button exists for whoever may post: editors and users with a personal page",
			service.contains("if (canPost)") && service.indexOf("if (canPost)") < service.indexOf("submit.setId(") && !service.contains("if (canEdit)\n\t\t{\n\t\t\tfinal UIButtonSpecSubmit"));
		HomePageTest.check("the hidden fields of the post are written for the same users", service.indexOf("if (pCanPost)") > 0 && service.indexOf("if (pCanPost)") < service.indexOf("name=\\\"hpAction\\\""));
		HomePageTest.check("the builder's material is read when the builder opens only", service.contains("if (full)\n\t\t{\n\t\t\tfinal ArrayNode pages"));
		HomePageTest.check("the blocks of a page are read together, on the home pages' own pool, and can be told not to",
			data.contains("HomePagePool.all(pTasks)") && data.contains("ebx.layoutDesigner.homePage.parallel") && !data.contains("Engine."));
		HomePageTest.check("the quality and count blocks may be shared, the record lists never",
			data.contains("HomePageData.sharedKey(pSession, table, pLocale, \"quality\", pBlock)") && data.contains("HomePageData.sharedKey(pSession, table, pSession.getLocale(), \"count\", it)")
				&& data.contains("HomePageData.key(pSession, pLocale, \"records\", pBlock)"));
		HomePageTest.check("an answer is shared only by users who see every record of the table",
			data.contains("HomePageData.size(pTable, pSession) == HomePageData.size(pTable, null)") && data.contains("return \"user\\u0002\" + user;"));
		HomePageTest.check("the table's validation report goes through the one-computation cache", data.contains("HomePageCache.compute(cacheKey, pStamp, pNow, pMaxAge, () -> HomePageData.readReport(pTable))"));
		HomePageTest.check("the records of a message on the table are read", data.contains("item.getSubjectForTable()") && data.contains("onTable.getRecords()"));
		HomePageTest.check("the \"too many messages\" notice is not a message", data.contains("item.isValidationMessageThresholdItem()"));
		HomePageTest.check("a cut report is said so: its figures are minimums", data.contains("out.cut = true") && data.contains("out.put(\"reportCut\", true)"));
		HomePageTest.check("the table itself is checked, not only its dataset", data.contains("HomePageData.hidden(pSession, node, dataset)"));
		HomePageTest.check("a column is checked record by record", data.contains("HomePageData.hidden(pSession, c, r) ? \"\""));
		HomePageTest.check("no field reaches a page without the permission test",
			!data.contains("HomePageData.field(table, pBlock") && !data.contains("HomePageData.field(table, c.asText())") && !data.contains("defaultColumns(table)"));

		HomePageTest.announcements(root, base, service);
		HomePageTest.mcpChecks(root, base);

		if (HomePageTest.failures > 0)
		{
			System.out.println(HomePageTest.failures + " home page check(s) failed");
			System.exit(1);
		}
	}

	/** Announcements: dates, states, who sees what, what a save refuses, how the MCP tools change the list. */
	private static void announcements(final String pRoot, final String pBase, final String pService) throws Exception
	{
		final java.util.TimeZone paris = java.util.TimeZone.getTimeZone("Europe/Paris");
		final long start = HomePageAnnouncements.instant("2026-12-01", paris, false).longValue();
		final long endOfDay = HomePageAnnouncements.instant("2026-12-05", paris, true).longValue();
		final long noon = HomePageAnnouncements.instant("2026-12-05T12:00", paris, true).longValue();
		HomePageTest.check("a date alone ends at the last millisecond of that day", endOfDay - HomePageAnnouncements.instant("2026-12-05", paris, false).longValue() == 24L * 3600_000L - 1L);
		HomePageTest.check("a date and a time is that minute, in the server's time zone",
			noon - HomePageAnnouncements.instant("2026-12-05", paris, false).longValue() == 12L * 3600_000L);
		HomePageTest.check("a blank date is no bound", HomePageAnnouncements.instant("  ", paris, false) == null);
		boolean refused = false;
		try
		{
			HomePageAnnouncements.instant("2026-02-30", paris, false);
		}
		catch (final IllegalArgumentException ex)
		{
			refused = true;
		}
		HomePageTest.check("an impossible date is refused, not rolled over", refused);

		final JsonNode ann = HomePageTest.JSON.readTree("{\"id\":\"m1\",\"level\":\"warn\",\"head\":{\"en-US\":\"Maintenance\"},\"from\":\"2026-12-01\",\"until\":\"2026-12-05T12:00\"}");
		HomePageTest.check("before from: scheduled", "scheduled".equals(HomePageAnnouncements.state(ann, start - 1, paris)));
		HomePageTest.check("from the first minute: on display", "active".equals(HomePageAnnouncements.state(ann, start, paris)));
		HomePageTest.check("after until: ended", "ended".equals(HomePageAnnouncements.state(ann, noon + 1, paris)));

		final JsonNode bad = HomePageTest.JSON.readTree("[{\"id\":\"a b\",\"level\":\"urgent\"},{\"id\":\"x\",\"text\":\"t\",\"from\":\"2026-12-05\",\"until\":\"2026-12-01\"},"
			+ "{\"id\":\"x\",\"text\":\"t\",\"until\":\"demain\",\"roles\":\"Sales\",\"dismiss\":\"yes\"}]");
		final java.util.List<String> problems = HomePageAnnouncements.problems(bad, paris);
		final String all = String.join("\n", problems);
		HomePageTest.check("a malformed id, an unknown level, no text are refused",
			all.contains("announcements[0].id:") && all.contains("announcements[0].level:") && all.contains("announcements[0]: a title or a text is needed"));
		HomePageTest.check("until before from is refused", all.contains("announcements[1]: until is before from"));
		HomePageTest.check("an id used twice, a date that is not one, roles and dismiss of the wrong type are refused",
			all.contains("announcements[2].id: \"x\" is used twice") && all.contains("announcements[2].until:") && all.contains("announcements[2].roles:")
				&& all.contains("announcements[2].dismiss:"));
		HomePageTest.check("a valid announcement has no problem", HomePageAnnouncements.problems(HomePageTest.JSON.createArrayNode().add(ann), paris).isEmpty());
		HomePageTest.check("a page without announcements has no problem", HomePageAnnouncements.problems(null, paris).isEmpty());
		final java.util.List<String> warnings = HomePageAnnouncements.warnings(HomePageTest.JSON.readTree(
			"[{\"id\":\"a\",\"text\":\"t\",\"until\":\"2020-01-01\"},{\"id\":\"b\",\"text\":\"t\"}]"), start, paris);
		HomePageTest.check("an ended announcement and one without an end are warnings", warnings.size() == 2 && warnings.get(0).contains("already ended")
			&& warnings.get(1).contains("no end date"));

		final JsonNode page = HomePageTest.JSON.readTree("{\"announcements\":["
			+ "{\"id\":\"all\",\"text\":\"for everyone\"},"
			+ "{\"id\":\"fin\",\"text\":\"finance only\",\"roles\":[\"Finance\"]},"
			+ "{\"id\":\"stay\",\"text\":\"cannot be dismissed\",\"dismiss\":false,\"until\":\"2026-12-31\"},"
			+ "{\"id\":\"later\",\"text\":\"not yet\",\"from\":\"2027-01-01\"},"
			+ "{\"id\":\"old\",\"text\":\"over\",\"until\":\"2026-11-01\"},"
			+ "{\"id\":\"bad id\",\"text\":\"malformed\"}]}");
		final java.util.function.Predicate<String> sales = r -> "Sales".equals(r);
		final java.util.function.Predicate<String> finance = r -> "Finance".equals(r);
		HomePageTest.check("a user sees the announcements on display for everyone and for their roles",
			"[all, stay]".equals(HomePageTest.ids(HomePageAnnouncements.active(page, start, paris, sales, null)))
				&& "[all, fin, stay]".equals(HomePageTest.ids(HomePageAnnouncements.active(page, start, paris, finance, null))));
		HomePageTest.check("an announcement read is not shown again, one that cannot be dismissed still is",
			"[stay]".equals(HomePageTest.ids(HomePageAnnouncements.active(page, start, paris, sales, new HashSet<String>(Arrays.asList("all", "stay"))))));
		HomePageTest.check("only what the page draws is sent", HomePageAnnouncements.active(page, start, paris, sales, null).get(1).has("until")
			&& !HomePageAnnouncements.active(page, start, paris, finance, null).get(1).has("roles"));
		HomePageTest.check("the post button is needed when one announcement may be dismissed",
			HomePageAnnouncements.anyDismissible(page, start, paris, sales)
				&& !HomePageAnnouncements.anyDismissible(HomePageTest.JSON.readTree("{\"announcements\":[{\"id\":\"s\",\"text\":\"t\",\"dismiss\":false}]}"), start, paris, sales));

		final ObjectNode body = (ObjectNode) HomePageTest.JSON.readTree("{\"rows\":[]}");
		final boolean replaced1 = HomePageAnnouncements.upsert(body, (ObjectNode) HomePageTest.JSON.readTree("{\"id\":\"m\",\"text\":\"one\"}"));
		final boolean replaced2 = HomePageAnnouncements.upsert(body, (ObjectNode) HomePageTest.JSON.readTree("{\"id\":\"m\",\"text\":\"two\"}"));
		HomePageTest.check("the same id replaces, a new one adds", !replaced1 && replaced2 && body.path("announcements").size() == 1
			&& "two".equals(body.path("announcements").get(0).path("text").asText()));
		HomePageTest.check("removing the last one leaves the page as it was", HomePageAnnouncements.remove(body, "m") && !body.has("announcements")
			&& !HomePageAnnouncements.remove(body, "m"));
		final JsonNode loc = HomePageAnnouncements.localized(HomePageTest.JSON.getNodeFactory().textNode("Hi"), Arrays.asList("en-US", "fr-FR"));
		HomePageTest.check("a plain text is given to every locale, an object is kept", "Hi".equals(loc.path("fr-FR").asText()) && "Hi".equals(loc.path("en-US").asText())
			&& HomePageAnnouncements.localized(loc, Arrays.asList("it-IT")) == loc);
		HomePageTest.check("an unknown setting of an announcement is named", HomePageAnnouncements.unknownKeys(HomePageTest.JSON.readTree("{\"id\":\"a\",\"colour\":\"red\"}")).equals(Arrays.asList("colour")));

		HomePageTest.check("the page checks its announcements before a save, in the builder too",
			pService.contains("HomePageUserService.checkAnnouncements(body);") && pService.indexOf("HomePageUserService.checkAnnouncements(body);")
				!= pService.lastIndexOf("HomePageUserService.checkAnnouncements(body);"));
		HomePageTest.check("\"Got it\" is recorded only for an announcement that may be dismissed",
			pService.contains("if (ann != null && HomePageAnnouncements.dismissible(ann))"));
		HomePageTest.check("one \"Got it\" covers every page that carries the same announcement",
			pService.contains("HomePageStore.markRead(repository, session, HomePageStore.pagesWith(repository, row.getString(HomePageStore.CODE), ann), target);"));
		HomePageTest.check("announcements are read from the page, not from a user's own copy",
			pService.contains("out.set(\"announcements\", HomePageAnnouncements.active(body, now,"));
		final String xsd = new String(Files.readAllBytes(Paths.get(pRoot + "/ebx-layout-designer/src/main/webapp/WEB-INF/ebx/schemas/LayoutDesigner.xsd")), StandardCharsets.UTF_8);
		HomePageTest.check("the read table is keyed by user, page and announcement", xsd.contains("HomePageRead") && xsd.contains("/user /page /announcement"));
	}

	/** The checks of the MCP tools that need no server, and the list of components shared with the page script. */
	private static void mcpChecks(final String pRoot, final String pBase) throws Exception
	{
		final String js = new String(Files.readAllBytes(Paths.get(pRoot + "/ebx-layout-designer/src/main/webapp/www/homepage.js")), StandardCharsets.UTF_8);
		final int from = js.indexOf("const COMP = {");
		final int to = js.indexOf("\n};", from);
		final java.util.Set<String> comps = new java.util.LinkedHashSet<String>();
		final java.util.regex.Matcher m = java.util.regex.Pattern.compile("\n  ([A-Za-z]+):\\{").matcher(js.substring(from, to));
		while (m.find())
		{
			comps.add(m.group(1));
		}
		HomePageTest.check("the MCP check knows the components the page draws, no more", comps.equals(HomePageMcp.BLOCK_TYPES));
		HomePageTest.check("an undo back to the opened page is not \"changed, not saved\"",
			js.contains("base = stateKey();") && js.matches("(?s).*function undo\\(\\)[^\\n]*\\n[^\\n]*recheck\\(\\);.*") && js.contains("recheck(body);"));
		final String css = new String(Files.readAllBytes(Paths.get(pRoot + "/ebx-layout-designer/src/main/webapp/www/homepage.css")), StandardCharsets.UTF_8);
		HomePageTest.check("a long value in a record list is cut inside its card, whole in the tooltip",
			css.contains(".hp-rl a>span,.hp-rl .x>span{flex:1;min-width:0;overflow:hidden}") && css.contains("white-space:nowrap;display:block}") && js.contains("const tip = ` title=\"${esc("));

		final HomePageMcp mcp = new HomePageMcp(null, null, null, null);
		final JsonNode page = HomePageTest.JSON.readTree("{\"rows\":[{\"c\":[[\"a\",\"ghost\"]]},{\"c\":[[\"a\"]]},{\"c\":\"x\"}],"
			+ "\"blocks\":{\"a\":{\"type\":\"text\"},\"lost\":{\"type\":\"heading\"},\"z\":{\"type\":\"marquee\"},\"r\":{\"type\":\"records\"}},"
			+ "\"variants\":[{\"id\":\"std\",\"rows\":[],\"blocks\":{\"a\":{\"type\":\"text\"}}},{\"id\":\"v2\",\"blocks\":{}}],"
			+ "\"announcements\":[{\"id\":\"n\",\"text\":\"t\",\"colour\":\"red\"},{\"id\":\"n\"}]}");
		final java.util.List<LayoutMcpTools.Finding> findings = mcp.check(page);
		final StringBuilder err = new StringBuilder();
		final StringBuilder warn = new StringBuilder();
		for (final LayoutMcpTools.Finding f : findings)
		{
			(f.error ? err : warn).append(f.where).append(": ").append(f.text).append('\n');
		}
		final String e = err.toString();
		final String w = warn.toString();
		HomePageTest.check("a row naming a block that does not exist, a block placed twice, a row without columns are errors",
			e.contains("rows[0].c[0]: names block \"ghost\"") && e.contains("rows[1].c[0]: block \"a\" is placed twice") && e.contains("rows[2].c:"));
		HomePageTest.check("an unknown component is an error, a block in no row a warning",
			e.contains("blocks.z.type: unknown component \"marquee\"") && w.contains("blocks.lost: not placed in any row"));
		HomePageTest.check("a data block without its table is an error (checked before any read)", e.contains("blocks.r: ds, dataset and table are needed"));
		HomePageTest.check("a variant called std, or a block id of another version, are errors",
			e.contains("variants[0].id:") && e.contains("variants[0].blocks.a: the id \"a\" is used in another version"));
		HomePageTest.check("a variant for no role is a warning", w.contains("variants[1].roles: no role"));
		HomePageTest.check("announcements are checked with the rules of a save", e.contains("announcements[1].id: \"n\" is used twice")
			&& e.contains("announcements[1]: a title or a text is needed") && w.contains("announcements[0].colour: unknown setting"));
		HomePageTest.check("the Data Services form of a built-in profile becomes the name a page knows",
			"administrator".equals(mcp.plainRole("Badministrator")) && "everyone".equals(mcp.plainRole(" Beveryone ")) && "Sales".equals(mcp.plainRole("Sales")));
		final java.util.List<LayoutMcpTools.Finding> roleFindings = mcp.check(HomePageTest.JSON.readTree(
			"{\"announcements\":[{\"id\":\"a\",\"text\":\"t\",\"until\":\"2099-01-01\",\"roles\":[\"Badministrator\"]}]}"));
		HomePageTest.check("a role written as Data Services writes it is a warning, not an error",
			!LayoutMcpTools.hasError(roleFindings) && roleFindings.size() == 1 && roleFindings.get(0).text.contains("(\"administrator\")"));
		HomePageTest.check("announcements posted by the MCP server carry plain role names", mcp.complete(HomePageTest.JSON.readTree(
			"{\"text\":\"t\",\"roles\":[\"Badministrator\",\"Sales\"]}")).path("roles").toString().equals("[\"administrator\",\"Sales\"]"));
		HomePageTest.check("a page that is not an object is refused", LayoutMcpTools.hasError(mcp.check(HomePageTest.JSON.readTree("[1]"))));
		HomePageTest.check("a page of texts only is valid", !LayoutMcpTools.hasError(mcp.check(HomePageTest.JSON.readTree(
			"{\"rows\":[{\"c\":[[\"a\"],[\"b\"]]}],\"blocks\":{\"a\":{\"type\":\"text\"},\"b\":{\"type\":\"news\",\"items\":[{\"title\":\"x\"}]}}}"))));

		final String tools = new String(Files.readAllBytes(Paths.get(pBase + "LayoutMcpTools.java")), StandardCharsets.UTF_8);
		boolean listed = true;
		for (final String t : new String[] { "homepage_list", "homepage_get", "homepage_validate", "homepage_put", "homepage_announce", "homepage_unannounce" })
		{
			listed &= LayoutMcpTools.tool(t) != null && tools.contains("case \"" + t + "\":");
		}
		HomePageTest.check("the six home page tools are listed and answered", listed);
		HomePageTest.check("only the read tools are marked read only", LayoutMcpTools.tool("homepage_list").readOnly && LayoutMcpTools.tool("homepage_validate").readOnly
			&& !LayoutMcpTools.tool("homepage_put").readOnly && !LayoutMcpTools.tool("homepage_announce").readOnly && !LayoutMcpTools.tool("homepage_unannounce").readOnly);
		final String hp = new String(Files.readAllBytes(Paths.get(pBase + "HomePageMcp.java")), StandardCharsets.UTF_8);
		HomePageTest.check("a save from the MCP server is checked first, and refused on a version conflict",
			hp.contains("if (LayoutMcpTools.hasError(findings))") && hp.contains("\"VERSION_CONFLICT\"") && hp.indexOf("hasError(findings)") < hp.indexOf("HomePageStore.save("));
		HomePageTest.check("an announcement on every page is checked on every page before the first write",
			hp.indexOf("bodies.add(body);") < hp.indexOf("p.put(\"version\", HomePageStore.save("));
	}

	private static String ids(final JsonNode pList)
	{
		final java.util.List<String> out = new java.util.ArrayList<String>();
		for (final JsonNode a : pList)
		{
			out.add(a.path("id").asText());
		}
		return out.toString();
	}

	/** A session that is, or is not, an administrator, and holds these roles. */
	private static Session session(final boolean pAdministrator, final String... pRoles)
	{
		final Set<Profile> held = new HashSet<Profile>();
		for (final String r : pRoles)
		{
			held.add(Profile.forSpecificRole(r));
		}
		return (Session) Proxy.newProxyInstance(HomePageTest.class.getClassLoader(), new Class<?>[] { Session.class }, new InvocationHandler()
		{
			@Override
			public Object invoke(final Object pProxy, final Method pMethod, final Object[] pArgs)
			{
				if ("isUserInRole".equals(pMethod.getName()))
				{
					final Object profile = pArgs[0];
					return Boolean.valueOf(Profile.ADMINISTRATOR.equals(profile) ? pAdministrator : held.contains(profile));
				}
				return null;
			}
		});
	}

	/** Runs the same call from that many threads released at the same time; true when every one of them got the value. */
	private static boolean together(final int pThreads, final java.util.concurrent.Callable<Object> pCall, final Object pExpected) throws Exception
	{
		final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
		final java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(pThreads);
		try
		{
			final java.util.List<java.util.concurrent.Future<Object>> all = new java.util.ArrayList<java.util.concurrent.Future<Object>>();
			for (int i = 0; i < pThreads; i++)
			{
				all.add(pool.submit(() -> {
					go.await();
					return pCall.call();
				}));
			}
			go.countDown();
			boolean ok = true;
			for (final java.util.concurrent.Future<Object> f : all)
			{
				ok &= pExpected.equals(f.get(30, java.util.concurrent.TimeUnit.SECONDS));
			}
			return ok;
		}
		finally
		{
			pool.shutdownNow();
		}
	}

	private static HomePageData.ReportItem item(final boolean pError, final String... pKeys)
	{
		final HomePageData.ReportItem one = new HomePageData.ReportItem(pError);
		for (final String k : pKeys)
		{
			one.add(null, k);
		}
		return one;
	}

	/** Errors, warnings and records in error counted from a table's report, messages on the table included. */
	private static void reportTally()
	{
		final java.util.Set<String> all = new java.util.HashSet<String>(Arrays.asList("1", "2", "3", "4"));
		// a message on one record, a uniqueness message on the table naming two records, one on records 2 and 3, a warning
		final java.util.List<HomePageData.ReportItem> items = Arrays.asList(HomePageTest.item(true, "1"), HomePageTest.item(true, "2", "3"),
			HomePageTest.item(true, "3", "2"), HomePageTest.item(false, "4"));
		int[] n = HomePageData.tally(items, all, false, true, r -> false);
		HomePageTest.check("a message on the table counts the records it names", n[0] == 3 && n[1] == 1 && n[2] == 3);
		// the defect: every error on the table, none on a single record
		n = HomePageData.tally(Arrays.asList(HomePageTest.item(true, "1", "2"), HomePageTest.item(true, "3")), all, false, true, r -> false);
		HomePageTest.check("errors reported on the table are records in error", n[0] == 2 && n[2] == 3);
		final java.util.Set<String> two = new java.util.HashSet<String>(Arrays.asList("1", "2"));
		n = HomePageData.tally(items, two, true, false, r -> false);
		HomePageTest.check("with a filter, only the records the block reads count", n[0] == 3 && n[1] == 0 && n[2] == 2);
		n = HomePageData.tally(Arrays.asList(HomePageTest.item(true), HomePageTest.item(false)), two, false, true, r -> false);
		HomePageTest.check("a message naming no record counts, without a record", n[0] == 1 && n[1] == 1 && n[2] == 0);
		n = HomePageData.tally(Arrays.asList(HomePageTest.item(true)), two, true, true, r -> false);
		HomePageTest.check("a message naming no record does not count under a filter", n[0] == 0);
		n = HomePageData.tally(Arrays.asList(HomePageTest.item(true, "9")), two, false, false, r -> true);
		HomePageTest.check("a record hidden from the user does not count when the scan was cut short", n[0] == 0 && n[2] == 0);
		n = HomePageData.tally(Arrays.asList(HomePageTest.item(true, "9")), two, false, false, r -> false);
		HomePageTest.check("a record past the scan the user may see counts", n[0] == 1 && n[2] == 1);
	}

	private static void check(final String pWhat, final boolean pOk)
	{
		System.out.println((pOk ? "ok   " : "FAIL ") + pWhat);
		if (!pOk)
		{
			HomePageTest.failures++;
		}
	}
}
