package com.on.ebx.layout.designer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.LayoutStore;
import com.onwbp.base.text.UserMessage;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.service.OperationException;
import com.orchestranetworks.service.Profile;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.userservice.UserServiceRequest;
import com.orchestranetworks.workflow.ProcessInstance;
import com.orchestranetworks.workflow.ProcessLauncherResult;
import com.orchestranetworks.workflow.PublishedProcess;
import com.orchestranetworks.workflow.PublishedProcessKey;
import com.orchestranetworks.workflow.UserTask;
import com.orchestranetworks.workflow.WorkItemKey;
import com.orchestranetworks.workflow.WorkflowEngine;

/**
 * The "Start a request" block of a home page (1.32.0): buttons that launch a published workflow as the user who clicks,
 * through the public workflow API ({@code WorkflowEngine.getProcessLauncher}). A workflow is offered only to users EBX lets
 * launch it ({@code isUserAuthorizedToLaunch}), and a launch is accepted only for a workflow a "Start a request" block of the
 * page names (or a block that offers every workflow), and checked again then. When the new request's first task is the
 * user's to do, the page opens it; otherwise it says the request was sent.
 * <p>
 * Block settings: {@code pubs} = publication names in the order shown, empty for every workflow the user may launch;
 * {@code style} = {@code tiles} (default), {@code buttons} or {@code list}; {@code desc} shows each workflow's description.
 */
final class HomePageLaunch
{
	/** How long the launch waits for the first task of the new request (its first steps may run after the launch returns). */
	static final long WAIT_MS = 4_000L;
	static final int MAX_ALL = 40;

	private HomePageLaunch()
	{
	}

	/** The workflows a block offers to the user: [{k, l, d}], in the block's order, those the user may launch only. */
	static ObjectNode read(final Repository pRepository, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		if (pSession.getUserReference() == null)
		{
			throw new IllegalArgumentException("denied");
		}
		final String key = HomePageData.key(pSession, pLocale, "launch", pBlock);
		return ((ObjectNode) HomePageCache.compute(key, 0L, System.currentTimeMillis(), HomePageCache.maxAgeMillis(), () -> {
			final WorkflowEngine engine = WorkflowEngine.getFromRepository(pRepository, pSession);
			final Set<String> names = HomePageTasks.pubs(pBlock);
			final List<PublishedProcessKey> keys = new ArrayList<PublishedProcessKey>();
			if (names.isEmpty())
			{
				keys.addAll(engine.getPublishedKeys());
			}
			else
			{
				// the block's order (pubs is a list; HomePageTasks.pubs keeps only the set)
				for (final JsonNode p : pBlock.path("pubs"))
				{
					final String s = p.asText("").trim();
					if (!s.isEmpty())
					{
						keys.add(PublishedProcessKey.forName(s));
					}
				}
			}
			final ObjectNode out = LayoutStore.json().createObjectNode();
			final ArrayNode list = out.putArray("pubs");
			int hidden = 0;
			for (final PublishedProcessKey k : keys)
			{
				if (k == null || k.getName() == null || names.isEmpty() && list.size() >= HomePageLaunch.MAX_ALL)
				{
					continue;
				}
				try
				{
					final PublishedProcess p = engine.getPublishedProcess(k);
					if (p == null || !p.isAvailable() || !engine.isUserAuthorizedToLaunch(k))
					{
						hidden++;
						continue;
					}
					final ObjectNode o = list.addObject();
					o.put("k", k.getName());
					o.put("l", HomePageLaunch.text(p.getLabel(), pLocale, k.getName()));
					final String d = HomePageLaunch.text(p.getDescription(), pLocale, "");
					if (!d.isEmpty())
					{
						o.put("d", d);
					}
				}
				catch (final RuntimeException ex)
				{
					// a name no publication has, or one the user may not see
					hidden++;
				}
			}
			out.put("hidden", hidden);
			return out;
		})).deepCopy();
	}

	/** True when one of the page's versions has a "Start a request" block: its readers may post a launch. */
	static boolean anyIn(final JsonNode pPage)
	{
		return !HomePageLaunch.blocks(pPage).isEmpty();
	}

	/** True when a "Start a request" block of the page offers this workflow (by name, or by offering every workflow). */
	static boolean offers(final JsonNode pPage, final String pPublication)
	{
		for (final JsonNode b : HomePageLaunch.blocks(pPage))
		{
			final Set<String> names = HomePageTasks.pubs(b);
			if (names.isEmpty() || names.contains(pPublication))
			{
				return true;
			}
		}
		return false;
	}

	private static List<JsonNode> blocks(final JsonNode pPage)
	{
		final List<JsonNode> out = new ArrayList<JsonNode>();
		if (pPage == null)
		{
			return out;
		}
		final List<JsonNode> all = new ArrayList<JsonNode>();
		all.add(pPage.path("blocks"));
		for (final JsonNode v : pPage.path("variants"))
		{
			all.add(v.path("blocks"));
		}
		for (final JsonNode blocks : all)
		{
			for (final Iterator<Map.Entry<String, JsonNode>> it = blocks.fields(); it.hasNext();)
			{
				final JsonNode b = it.next().getValue();
				if ("launch".equals(b.path("type").asText()))
				{
					out.add(b);
				}
			}
		}
		return out;
	}

	/** What a launch gave: the first task to open, or the request's label when the next step is someone else's. */
	static final class Launched
	{
		String workItem;
		String label;
	}

	/** Launches the workflow as the user of the request. EBX's own refusal (rights, inputs the workflow needs) is thrown. */
	static Launched launch(final UserServiceRequest pRequest, final Session pSession, final String pPublication, final Locale pLocale) throws OperationException
	{
		final WorkflowEngine engine = WorkflowEngine.getFromUserServiceContext(pRequest);
		final PublishedProcessKey key = PublishedProcessKey.forName(pPublication);
		if (!engine.isUserAuthorizedToLaunch(key))
		{
			throw new IllegalArgumentException("denied");
		}
		final ProcessLauncherResult result = engine.getProcessLauncher(key).launchProcessWithResult();
		final Launched out = new Launched();
		WorkItemKey item = result.getWorkItemKey();
		final long until = System.currentTimeMillis() + HomePageLaunch.WAIT_MS;
		ProcessInstance pi = null;
		while (item == null && System.currentTimeMillis() < until)
		{
			pi = result.getProcessInstanceKey() == null ? null : engine.getProcessInstance(result.getProcessInstanceKey());
			final List<UserTask.WorkItem> items = pi == null ? null : pi.getWorkItems();
			if (items != null)
			{
				for (final UserTask.WorkItem wi : items)
				{
					if (wi.getState() != null && !wi.getState().isCompleted() && !wi.getState().isError())
					{
						item = wi.getWorkItemKey();
						break;
					}
				}
			}
			if (item == null)
			{
				if (pi == null || pi.isCompleted())
				{
					break;
				}
				try
				{
					Thread.sleep(250L);
				}
				catch (final InterruptedException ex)
				{
					Thread.currentThread().interrupt();
					break;
				}
			}
		}
		if (pi == null && result.getProcessInstanceKey() != null)
		{
			pi = engine.getProcessInstance(result.getProcessInstanceKey());
		}
		out.label = pi == null ? pPublication : HomePageLaunch.text(pi.getLabel(), pLocale, pPublication);
		if (item != null && HomePageLaunch.mine(engine.getWorkItem(item), pSession))
		{
			out.workItem = HomePageTasks.predicate(item.getXPathPredicate());
		}
		return out;
	}

	/** True when the task is the user's to do: allocated to them, or offered to one of their roles. */
	static boolean mine(final UserTask.WorkItem pItem, final Session pSession)
	{
		if (pItem == null)
		{
			return false;
		}
		if (pItem.getUserReference() != null)
		{
			return pItem.getUserReference().equals(pSession.getUserReference());
		}
		final List<Profile> offered = pItem.getOfferedToProfiles();
		if (offered != null)
		{
			final Set<Profile> seen = new LinkedHashSet<Profile>(offered);
			for (final Profile p : seen)
			{
				try
				{
					if (pSession.isUserInRole(p))
					{
						return true;
					}
				}
				catch (final RuntimeException ex)
				{
					// not a role
				}
			}
		}
		return false;
	}

	private static String text(final UserMessage pMessage, final Locale pLocale, final String pDefault)
	{
		if (pMessage == null)
		{
			return pDefault;
		}
		try
		{
			final String s = pMessage.formatMessage(pLocale);
			return s == null || s.trim().isEmpty() ? pDefault : s.trim();
		}
		catch (final RuntimeException ex)
		{
			return pDefault;
		}
	}
}
