package com.on.ebx.layout.designer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.LayoutStore;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.base.text.UserMessage;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.service.Profile;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.directory.DirectoryHandler;
import com.orchestranetworks.workflow.ProcessInstance;
import com.orchestranetworks.workflow.ProcessInstanceKey;
import com.orchestranetworks.workflow.PublishedProcess;
import com.orchestranetworks.workflow.PublishedProcessKey;
import com.orchestranetworks.workflow.UserTask;
import com.orchestranetworks.workflow.WorkflowEngine;

/**
 * The "My tasks" block of a home page (1.32.0): the workflow work items waiting for the user who opens the page, read with
 * the public API and the user's own session, as EBX's inbox lists them: the items allocated to the user
 * ({@code WorkflowEngine.getWorkItemsAllocatedToUser}, states allocated and started) and those offered to one of their roles
 * ({@code getWorkItemsOfferedToSession}, state offered). Nothing is written: opening a task is EBX's inbox, reached by a
 * link the page builds from the work item's key.
 * <p>
 * Block settings: {@code show} = {@code all} (default), {@code mine} (allocated to me), {@code offered} (offered to my roles);
 * {@code pubs} = publication names, empty for every workflow; {@code max} rows (1 to 50, default 6); {@code sort} =
 * {@code oldest} (default) or {@code newest}. Tasks past their deadline always come first.
 * <p>
 * The answer is kept per user like the other blocks ({@link HomePageCache}), and given again while EBX has not written in
 * its workflow tables since: when they cannot be found, it is kept {@value #FALLBACK_AGE_MS} ms at most.
 */
final class HomePageTasks
{
	static final int MAX_ROWS = 50;
	static final int DEFAULT_ROWS = 6;
	/** Work items looked at, at most, per user and display: an inbox larger than that is counted from these. */
	static final int MAX_ITEMS = 500;
	/** How long an answer is kept when EBX's workflow tables cannot be found to tell whether something moved. */
	static final long FALLBACK_AGE_MS = 15_000L;
	/** The two technical datasets ON EBX keeps its workflows in, found by name (product names, not a documented contract). */
	private static final String[][] WORKFLOW_DATASETS = { { "ebx-workflow-execution", "execution" }, { "ebx-workflow-history", "history" } };

	private HomePageTasks()
	{
	}

	/** One work item as the block needs it: what the pure part ({@link #shape}) sorts, filters and counts. */
	static final class Item
	{
		/** The work item's key as an XPath predicate: what the inbox's link selects. */
		String key = "";
		String label = "";
		String description = "";
		/** The label of the workflow instance (the request), and the name and label of its publication. */
		String workflow = "";
		String pub = "";
		String pubLabel = "";
		/** offered, allocated, started */
		String state = "offered";
		/** Who it is offered to (role labels), for an offered item. */
		String offeredTo = "";
		long since;
		boolean late;

		Item()
		{
		}

		Item(final String pKey, final String pPub, final String pState, final long pSince, final boolean pLate)
		{
			this.key = pKey;
			this.pub = pPub;
			this.state = pState;
			this.since = pSince;
			this.late = pLate;
		}
	}

	/* ===================== the pure part ===================== */

	/** The publication names a block keeps, empty for every workflow. */
	static Set<String> pubs(final JsonNode pBlock)
	{
		final Set<String> out = new HashSet<String>();
		for (final JsonNode p : pBlock.path("pubs"))
		{
			final String s = p.asText("").trim();
			if (!s.isEmpty())
			{
				out.add(s);
			}
		}
		return out;
	}

	static String show(final JsonNode pBlock)
	{
		final String s = pBlock.path("show").asText("all");
		return "mine".equals(s) || "offered".equals(s) ? s : "all";
	}

	static int max(final JsonNode pBlock)
	{
		final int n = pBlock.path("max").asInt(HomePageTasks.DEFAULT_ROWS);
		return Math.max(1, Math.min(HomePageTasks.MAX_ROWS, n <= 0 ? HomePageTasks.DEFAULT_ROWS : n));
	}

	/**
	 * The block's answer from the user's work items: {@code total}, {@code mine} (allocated or started), {@code offered},
	 * {@code late}, and the first {@code rows} after the block's filters, late first, then by start date.
	 */
	static ObjectNode shape(final List<Item> pItems, final JsonNode pBlock, final boolean pCut)
	{
		final Set<String> pubs = HomePageTasks.pubs(pBlock);
		final String show = HomePageTasks.show(pBlock);
		final boolean newest = "newest".equals(pBlock.path("sort").asText(""));
		final List<Item> kept = new ArrayList<Item>();
		int mine = 0;
		int offered = 0;
		int late = 0;
		for (final Item it : pItems)
		{
			if (!pubs.isEmpty() && !pubs.contains(it.pub))
			{
				continue;
			}
			final boolean isMine = !"offered".equals(it.state);
			if ("mine".equals(show) && !isMine || "offered".equals(show) && isMine)
			{
				continue;
			}
			kept.add(it);
			if (isMine)
			{
				mine++;
			}
			else
			{
				offered++;
			}
			if (it.late)
			{
				late++;
			}
		}
		Collections.sort(kept, new Comparator<Item>()
		{
			@Override
			public int compare(final Item a, final Item b)
			{
				if (a.late != b.late)
				{
					return a.late ? -1 : 1;
				}
				final int bySince = newest ? Long.compare(b.since, a.since) : Long.compare(a.since, b.since);
				return bySince != 0 ? bySince : a.key.compareTo(b.key);
			}
		});
		final ObjectNode out = LayoutStore.json().createObjectNode();
		out.put("total", kept.size());
		out.put("mine", mine);
		out.put("offered", offered);
		out.put("late", late);
		if (pCut)
		{
			out.put("cut", true);
		}
		final ArrayNode rows = out.putArray("rows");
		final int max = HomePageTasks.max(pBlock);
		for (int i = 0; i < kept.size() && i < max; i++)
		{
			final Item it = kept.get(i);
			final ObjectNode r = rows.addObject();
			r.put("k", it.key);
			r.put("l", it.label);
			if (!it.description.isEmpty())
			{
				r.put("d", it.description);
			}
			r.put("wf", it.workflow);
			r.put("pub", it.pub);
			r.put("pubL", it.pubLabel);
			r.put("st", it.state);
			if (!it.offeredTo.isEmpty())
			{
				r.put("to", it.offeredTo);
			}
			if (it.since > 0)
			{
				r.put("since", it.since);
			}
			if (it.late)
			{
				r.put("late", true);
			}
		}
		return out;
	}

	/* ===================== reading EBX ===================== */

	/** The block's answer for the user of pSession, kept per user while EBX's workflow tables have not changed. */
	static ObjectNode read(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		if (pSession.getUserReference() == null)
		{
			throw new IllegalArgumentException("denied");
		}
		// the filters are applied to what is kept: one reading of the work items per user, whatever the blocks ask
		final String cacheKey = HomePageData.key(pSession, pLocale, "tasks", LayoutStore.json().createObjectNode());
		final Long signal = HomePageTasks.lastWorkflowWrite(pRepository);
		final long now = System.currentTimeMillis();
		final long maxAge = signal == null ? Math.min(HomePageCache.maxAgeMillis(), HomePageTasks.FALLBACK_AGE_MS) : HomePageCache.maxAgeMillis();
		final Snapshot items = (Snapshot) HomePageCache.compute(cacheKey, signal == null ? 0L : signal.longValue(), now, maxAge,
			() -> HomePageTasks.items(pRepository, pSession, pLocale));
		return HomePageTasks.shape(items.items, pBlock, items.cut);
	}

	/** The work items of one user, as read once: shared by every tasks block of their page. */
	static final class Snapshot
	{
		final List<Item> items;
		final boolean cut;

		Snapshot(final List<Item> pItems, final boolean pCut)
		{
			this.items = Collections.unmodifiableList(pItems);
			this.cut = pCut;
		}
	}

	private static Snapshot items(final Repository pRepository, final Session pSession, final Locale pLocale)
	{
		final WorkflowEngine engine = WorkflowEngine.getFromRepository(pRepository, pSession);
		final List<UserTask.WorkItem> found = new ArrayList<UserTask.WorkItem>();
		found.addAll(engine.getWorkItemsAllocatedToUser(pSession.getUserReference()));
		found.addAll(engine.getWorkItemsOfferedToSession(pSession));
		final DirectoryHandler dir = HomePageTasks.directory(pRepository);
		final Map<String, ProcessInstance> roots = new HashMap<String, ProcessInstance>();
		final Map<String, ProcessInstance> owns = new HashMap<String, ProcessInstance>();
		final Map<String, String> pubLabels = new HashMap<String, String>();
		final Set<String> seen = new HashSet<String>();
		final List<Item> out = new ArrayList<Item>();
		boolean cut = false;
		for (final UserTask.WorkItem wi : found)
		{
			if (wi == null || wi.getWorkItemKey() == null || !seen.add(wi.getWorkItemKey().format()))
			{
				continue;
			}
			final UserTask.WorkItem.State st = wi.getState();
			if (st == null || st.isCompleted() || st.isError())
			{
				continue;
			}
			if (out.size() >= HomePageTasks.MAX_ITEMS)
			{
				cut = true;
				break;
			}
			final Item it = new Item();
			it.key = HomePageTasks.predicate(wi.getWorkItemKey().getXPathPredicate());
			it.state = st.isStarted() ? "started" : st.isAllocated() || wi.getUserReference() != null ? "allocated" : "offered";
			final String specific = HomePageTasks.text(wi.getSpecificLabel(), pLocale);
			it.label = specific.isEmpty() ? HomePageTasks.text(wi.getLabel(), pLocale) : specific;
			it.description = HomePageTasks.text(wi.getDescription(), pLocale);
			final Date since = wi.getStartDate();
			it.since = since == null ? 0L : since.getTime();
			it.late = wi.hasReachedDeadline();
			if ("offered".equals(it.state))
			{
				it.offeredTo = HomePageTasks.offeredTo(dir, wi.getOfferedToProfiles(), pLocale);
			}
			// how long it has waited: EBX dates a work item when it is started; one only offered has no date, and the last
			// move of its own instance (the step that created it) stands for it
			if (it.since == 0L)
			{
				final ProcessInstance own = HomePageTasks.own(engine, wi.getProcessInstanceKey(), owns);
				final Date moved = own == null ? null : own.getLastModificationDate();
				it.since = moved == null ? 0L : moved.getTime();
			}
			// the request: the root instance (a task of a sub-workflow belongs to its parent's request)
			final ProcessInstance root = HomePageTasks.root(engine, wi.getProcessInstanceKey(), roots);
			if (root != null)
			{
				it.workflow = HomePageTasks.text(root.getLabel(), pLocale);
				final PublishedProcessKey pk = root.getPublishProcessKey();
				if (pk != null)
				{
					it.pub = String.valueOf(pk.getName());
					it.pubLabel = HomePageTasks.pubLabel(engine, pk, pLocale, pubLabels);
				}
			}
			out.add(it);
		}
		return new Snapshot(out, cut);
	}

	/** The instance a work item belongs to, kept per display; null when it cannot be read. */
	private static ProcessInstance own(final WorkflowEngine pEngine, final ProcessInstanceKey pKey, final Map<String, ProcessInstance> pKnown)
	{
		if (pKey == null)
		{
			return null;
		}
		final String k = pKey.format();
		if (!pKnown.containsKey(k))
		{
			ProcessInstance pi = null;
			try
			{
				pi = pEngine.getProcessInstance(pKey);
			}
			catch (final RuntimeException ex)
			{
				// not readable: no date
			}
			pKnown.put(k, pi);
		}
		return pKnown.get(k);
	}

	/** The top instance of a workflow (the request the user knows), kept per display. */
	private static ProcessInstance root(final WorkflowEngine pEngine, final ProcessInstanceKey pKey, final Map<String, ProcessInstance> pKnown)
	{
		if (pKey == null)
		{
			return null;
		}
		final String k = pKey.format();
		if (pKnown.containsKey(k))
		{
			return pKnown.get(k);
		}
		ProcessInstance pi = null;
		try
		{
			pi = pEngine.getProcessInstance(pKey);
			for (int depth = 0; pi != null && pi.isSubWorkflow() && pi.getParentKey() != null && depth < 10; depth++)
			{
				final ProcessInstance parent = pEngine.getProcessInstance(pi.getParentKey());
				if (parent == null)
				{
					break;
				}
				pi = parent;
			}
		}
		catch (final RuntimeException ex)
		{
			// an instance the user may not read: the task is still listed, without its request
		}
		pKnown.put(k, pi);
		return pi;
	}

	private static String pubLabel(final WorkflowEngine pEngine, final PublishedProcessKey pKey, final Locale pLocale, final Map<String, String> pKnown)
	{
		final String name = String.valueOf(pKey.getName());
		String l = pKnown.get(name);
		if (l == null)
		{
			try
			{
				final PublishedProcess p = pEngine.getPublishedProcess(pKey);
				l = p == null ? "" : HomePageTasks.text(p.getLabel(), pLocale);
			}
			catch (final RuntimeException ex)
			{
				l = "";
			}
			pKnown.put(name, l);
		}
		return l.isEmpty() ? name : l;
	}

	/** The published workflows, for the builder's picker: [{k: name, l: label}] in label order. */
	static ArrayNode publications(final Repository pRepository, final Session pSession, final Locale pLocale)
	{
		final WorkflowEngine engine = WorkflowEngine.getFromRepository(pRepository, pSession);
		final Map<String, String> byName = new LinkedHashMap<String, String>();
		final Map<String, String> known = new HashMap<String, String>();
		for (final PublishedProcessKey k : engine.getPublishedKeys())
		{
			if (k != null && k.getName() != null)
			{
				byName.put(k.getName(), HomePageTasks.pubLabel(engine, k, pLocale, known));
			}
		}
		final List<Map.Entry<String, String>> sorted = new ArrayList<Map.Entry<String, String>>(byName.entrySet());
		Collections.sort(sorted, new Comparator<Map.Entry<String, String>>()
		{
			@Override
			public int compare(final Map.Entry<String, String> a, final Map.Entry<String, String> b)
			{
				final int c = a.getValue().compareToIgnoreCase(b.getValue());
				return c != 0 ? c : a.getKey().compareTo(b.getKey());
			}
		});
		final ArrayNode out = LayoutStore.json().createArrayNode();
		for (final Map.Entry<String, String> e : sorted)
		{
			out.addObject().put("k", e.getKey()).put("l", e.getValue());
		}
		return out;
	}

	/** The names of the published workflows, for the MCP checks. */
	static Set<String> publicationNames(final Repository pRepository, final Session pSession)
	{
		final Set<String> out = new HashSet<String>();
		for (final PublishedProcessKey k : WorkflowEngine.getFromRepository(pRepository, pSession).getPublishedKeys())
		{
			if (k != null && k.getName() != null)
			{
				out.add(k.getName());
			}
		}
		return out;
	}

	/** A work item key's predicate, in brackets: what the inbox's {@code xpath} parameter takes. */
	static String predicate(final String pPredicate)
	{
		final String p = pPredicate == null ? "" : pPredicate.trim();
		return p.isEmpty() || p.startsWith("[") ? p : "[" + p + "]";
	}

	private static String offeredTo(final DirectoryHandler pDir, final List<Profile> pProfiles, final Locale pLocale)
	{
		if (pProfiles == null || pProfiles.isEmpty())
		{
			return "";
		}
		final List<String> names = new ArrayList<String>();
		for (final Profile p : pProfiles)
		{
			String n;
			try
			{
				n = pDir == null ? null : pDir.displayProfile(p, pLocale);
			}
			catch (final RuntimeException ex)
			{
				n = null;
			}
			names.add(n == null || n.isEmpty() ? p.format() : n);
		}
		return String.join(", ", names);
	}

	private static DirectoryHandler directory(final Repository pRepository)
	{
		try
		{
			return DirectoryHandler.getInstance(pRepository);
		}
		catch (final RuntimeException ex)
		{
			return null;
		}
	}

	private static String text(final UserMessage pMessage, final Locale pLocale)
	{
		if (pMessage == null)
		{
			return "";
		}
		try
		{
			final String s = pMessage.formatMessage(pLocale);
			return s == null ? "" : s.trim();
		}
		catch (final RuntimeException ex)
		{
			return "";
		}
	}

	/**
	 * When ON EBX last wrote into its own workflow tables, or null when unknown: a task allocated, completed, sent back or
	 * created moves it, and the kept answers of every user are then read again. Read with the public API (the last
	 * modification date of a table, which scans nothing) on the two technical datasets the product keeps its workflows in,
	 * found by name; nothing of their content is read.
	 */
	static Long lastWorkflowWrite(final Repository pRepository)
	{
		try
		{
			long last = 0L;
			for (final String[] where : HomePageTasks.WORKFLOW_DATASETS)
			{
				final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(where[0]));
				final Adaptation dataset = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(where[1]));
				if (dataset == null)
				{
					return null;
				}
				int tables = 0;
				final Deque<SchemaNode> todo = new ArrayDeque<SchemaNode>();
				todo.add(dataset.getSchemaNode());
				while (!todo.isEmpty())
				{
					final SchemaNode node = todo.poll();
					if (node.isTableNode())
					{
						tables++;
						final Date date = dataset.getTable(node.getPathInSchema()).getLastModificationDate();
						if (date != null && date.getTime() > last)
						{
							last = date.getTime();
						}
						continue;
					}
					for (final SchemaNode child : node.getNodeChildren())
					{
						todo.add(child);
					}
				}
				if (tables == 0)
				{
					return null;
				}
			}
			return last == 0L ? null : Long.valueOf(last);
		}
		catch (final RuntimeException | LinkageError ex)
		{
			return null;
		}
	}
}
