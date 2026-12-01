package com.on.ebx.layout.designer;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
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
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.PrimaryKey;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.service.OperationException;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureContext;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.Profile;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.ValueContextForUpdate;

/**
 * The home pages, table {@code /root/HomePage} of the module's own dataset: one row per page, its content as JSON
 * ({@code www/homepage.js} draws it). Reads ignore the session's rights (anybody who may open the service sees the
 * page); writes run with all privileges, after {@link #canEdit} has been checked by the caller.
 */
final class HomePageStore
{
	static final Path TABLE = Path.parse("/root/HomePage");
	static final Path CODE = Path.parse("./code");
	static final Path LABEL = Path.parse("./label");
	static final Path IS_DEFAULT = Path.parse("./isDefault");
	static final Path EDITORS = Path.parse("./editors");
	static final Path PAGE = Path.parse("./page");
	static final Path VERSION = Path.parse("./version");
	static final Path UPDATED_BY = Path.parse("./updatedBy");
	static final Path UPDATED_ON = Path.parse("./updatedOn");
	/** One user's own home page, built from a page that lets users personalise it ({@code "personal": true}). */
	static final Path USER_TABLE = Path.parse("/root/UserHomePage");
	static final Path U_USER = Path.parse("./user");
	static final Path U_PAGE = Path.parse("./page");
	static final Path U_VARIANT = Path.parse("./variant");
	static final Path U_BASE_VERSION = Path.parse("./baseVersion");
	static final Path U_BODY = Path.parse("./body");
	/** The announcements a user marked as read ("Got it"). */
	static final Path READ_TABLE = Path.parse("/root/HomePageRead");
	static final Path R_ANNOUNCEMENT = Path.parse("./announcement");
	static final Path R_READ_ON = Path.parse("./readOn");

	/** A page's code: what the perspective action names (parameter {@code hpPage}). */
	static final String CODE_PATTERN = "[A-Za-z0-9_.-]{1,80}";
	/** Tomcat refuses bigger form posts by default (maxPostSize = 2 MB): checked before writing. */
	static final int MAX_PAGE_CHARS = 1_900_000;

	private HomePageStore()
	{
	}

	/** The module's dataset, or null when it does not exist or its model does not have the table yet (not restarted). */
	static Adaptation dataset(final Repository pRepository)
	{
		final Adaptation dataset = LayoutStore.dataset(pRepository);
		if (dataset == null)
		{
			return null;
		}
		try
		{
			return dataset.getSchemaNode().getNode(HomePageStore.TABLE) == null ? null : dataset;
		}
		catch (final RuntimeException ex)
		{
			return null;
		}
	}

	static Adaptation find(final Repository pRepository, final String pCode)
	{
		final Adaptation dataset = HomePageStore.dataset(pRepository);
		if (dataset == null || pCode == null || pCode.isEmpty())
		{
			return null;
		}
		final AdaptationTable table = dataset.getTable(HomePageStore.TABLE);
		final PrimaryKey key = table.computePrimaryKey(new Object[] { pCode });
		return table.lookupAdaptationByPrimaryKey(key);
	}

	/** All the pages, in code order. */
	static List<Adaptation> all(final Repository pRepository)
	{
		final List<Adaptation> out = new ArrayList<Adaptation>();
		final Adaptation dataset = HomePageStore.dataset(pRepository);
		if (dataset == null)
		{
			return out;
		}
		final RequestResult rows = dataset.getTable(HomePageStore.TABLE).createRequest().execute();
		try
		{
			for (Adaptation row = rows.nextAdaptation(); row != null; row = rows.nextAdaptation())
			{
				out.add(row);
			}
		}
		finally
		{
			rows.close();
		}
		return out;
	}

	/** The page named by the perspective action; else the one marked default; else the first one; else null. */
	static Adaptation resolve(final Repository pRepository, final String pCode)
	{
		final Adaptation named = HomePageStore.find(pRepository, pCode);
		if (named != null)
		{
			return named;
		}
		final List<Adaptation> all = HomePageStore.all(pRepository);
		for (final Adaptation row : all)
		{
			if (Boolean.TRUE.equals(row.get(HomePageStore.IS_DEFAULT)))
			{
				return row;
			}
		}
		return all.isEmpty() ? null : all.get(0);
	}

	/** An administrator, or a user holding one of the page's editor roles (comma- or line-separated). */
	static boolean canEdit(final Session pSession, final Adaptation pRow)
	{
		if (pSession.isUserInRole(Profile.ADMINISTRATOR))
		{
			return true;
		}
		if (pRow == null)
		{
			return false;
		}
		for (final String role : HomePageStore.split(pRow.getString(HomePageStore.EDITORS)))
		{
			if (HomePageStore.hasRole(pSession, role))
			{
				return true;
			}
		}
		return false;
	}

	/** Creating, deleting and choosing the default page: administrators only. */
	static boolean canManage(final Session pSession)
	{
		return pSession.isUserInRole(Profile.ADMINISTRATOR);
	}

	static boolean hasRole(final Session pSession, final String pRole)
	{
		if (pRole == null || pRole.trim().isEmpty())
		{
			return false;
		}
		final String role = pRole.trim();
		try
		{
			if ("administrator".equalsIgnoreCase(role))
			{
				return pSession.isUserInRole(Profile.ADMINISTRATOR);
			}
			if ("everyone".equalsIgnoreCase(role))
			{
				return true;
			}
			return pSession.isUserInRole(Profile.forSpecificRole(role));
		}
		catch (final RuntimeException ex)
		{
			return false;
		}
	}

	static List<String> split(final String pText)
	{
		final List<String> out = new ArrayList<String>();
		if (pText == null)
		{
			return out;
		}
		for (final String s : pText.split("[,;\\n]"))
		{
			if (!s.trim().isEmpty())
			{
				out.add(s.trim());
			}
		}
		return out;
	}

	/** Every role named by the page's blocks ({@code blocks.*.roles}), so that the page knows which ones the user holds. */
	static Set<String> rolesOf(final JsonNode pPage)
	{
		final Set<String> out = new LinkedHashSet<String>();
		if (pPage == null)
		{
			return out;
		}
		for (final JsonNode v : pPage.path("variants"))
		{
			out.addAll(HomePageStore.rolesOf(v));
			for (final JsonNode r : v.path("roles"))
			{
				if (r.isTextual() && !r.asText().trim().isEmpty())
				{
					out.add(r.asText().trim());
				}
			}
		}
		final JsonNode blocks = pPage.path("blocks");
		if (blocks != null && blocks.isObject())
		{
			for (final Iterator<JsonNode> it = blocks.elements(); it.hasNext();)
			{
				for (final JsonNode r : it.next().path("roles"))
				{
					if (r.isTextual() && !r.asText().trim().isEmpty())
					{
						out.add(r.asText().trim());
					}
				}
			}
		}
		return out;
	}

	/**
	 * Removes the blocks the user may not see ("visible for" roles held by none of the user's roles), and the rows left
	 * empty. Done on the server for readers, so that a hidden block never reaches their browser.
	 */
	static void stripHidden(final ObjectNode pPage, final Session pSession)
	{
		final JsonNode blocks = pPage.path("blocks");
		if (!blocks.isObject())
		{
			return;
		}
		final Set<String> gone = new LinkedHashSet<String>();
		for (final Iterator<Map.Entry<String, JsonNode>> it = blocks.fields(); it.hasNext();)
		{
			final Map.Entry<String, JsonNode> e = it.next();
			final JsonNode roles = e.getValue().path("roles");
			if (!roles.isArray() || roles.size() == 0)
			{
				continue;
			}
			boolean seen = false;
			for (final JsonNode r : roles)
			{
				if (HomePageStore.hasRole(pSession, r.asText()))
				{
					seen = true;
					break;
				}
			}
			if (!seen)
			{
				gone.add(e.getKey());
				it.remove();
			}
		}
		if (gone.isEmpty())
		{
			return;
		}
		final JsonNode rows = pPage.path("rows");
		if (!rows.isArray())
		{
			return;
		}
		for (int i = rows.size() - 1; i >= 0; i--)
		{
			boolean any = false;
			for (final JsonNode col : rows.get(i).path("c"))
			{
				if (col.isArray())
				{
					for (int k = col.size() - 1; k >= 0; k--)
					{
						if (gone.contains(col.get(k).asText()))
						{
							((ArrayNode) col).remove(k);
						}
					}
					any |= col.size() > 0;
				}
			}
			if (!any)
			{
				((ArrayNode) rows).remove(i);
			}
		}
	}

	/* ===================== variants and personal pages ===================== */

	/** The page lets users make their own version of it ("Personalise my page"). */
	static boolean personalAllowed(final JsonNode pBody)
	{
		return pBody != null && pBody.path("personal").asBoolean(false);
	}

	/**
	 * The version of the page this user gets, as the layout designer does for forms: the first variant (in priority
	 * order) one of whose roles the user holds, else the standard page. Returns {id, name, settings, rows, blocks}.
	 */
	static ObjectNode variantFor(final JsonNode pBody, final Session pSession)
	{
		final ObjectNode out = LayoutStore.json().createObjectNode();
		if (pBody == null || !pBody.isObject())
		{
			return out;
		}
		JsonNode chosen = pBody;
		String id = "std";
		for (final JsonNode v : pBody.path("variants"))
		{
			boolean match = false;
			for (final JsonNode r : v.path("roles"))
			{
				if (HomePageStore.hasRole(pSession, r.asText()))
				{
					match = true;
					break;
				}
			}
			if (match)
			{
				chosen = v;
				id = v.path("id").asText("v");
				break;
			}
		}
		out.put("id", id);
		if (chosen.has("name"))
		{
			out.set("name", chosen.get("name").deepCopy());
		}
		for (final String k : new String[] { "settings", "rows", "blocks" })
		{
			if (chosen.has(k))
			{
				out.set(k, chosen.get(k).deepCopy());
			}
		}
		out.put("v", 1);
		return out;
	}

	private static Adaptation userDataset(final Repository pRepository)
	{
		final Adaptation dataset = HomePageStore.dataset(pRepository);
		try
		{
			return dataset == null || dataset.getSchemaNode().getNode(HomePageStore.USER_TABLE) == null ? null : dataset;
		}
		catch (final RuntimeException ex)
		{
			return null;
		}
	}

	/** The session user's own version of a page, or null. */
	static Adaptation findMine(final Repository pRepository, final Session pSession, final String pCode)
	{
		final Adaptation dataset = HomePageStore.userDataset(pRepository);
		if (dataset == null || pCode == null || pSession.getUserReference() == null)
		{
			return null;
		}
		final AdaptationTable table = dataset.getTable(HomePageStore.USER_TABLE);
		return table.lookupAdaptationByPrimaryKey(table.computePrimaryKey(new Object[] { pSession.getUserReference().getUserId(), pCode }));
	}

	/** Writes the session user's own version of a page: always the session's user, never another one. */
	static void saveMine(final Repository pRepository, final Session pSession, final String pCode, final String pVariant, final int pBaseVersion,
		final String pBody) throws OperationException
	{
		final Adaptation dataset = HomePageStore.userDataset(pRepository);
		if (dataset == null || pSession.getUserReference() == null)
		{
			throw OperationException.createError("The table " + HomePageStore.USER_TABLE.format() + " does not exist yet: restart EBX once after installing this version.");
		}
		if (pBody != null && pBody.length() > HomePageStore.MAX_PAGE_CHARS)
		{
			throw OperationException.createError("The page is too big (" + pBody.length() / 1024 + " KB): use image URLs rather than imported images.");
		}
		final String user = pSession.getUserReference().getUserId();
		final Adaptation existing = HomePageStore.findMine(pRepository, pSession, pCode);
		final AdaptationTable table = dataset.getTable(HomePageStore.USER_TABLE);
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, dataset.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final ValueContextForUpdate values = existing == null ? pContext.getContextForNewOccurrence(table) : pContext.getContext(existing.getAdaptationName());
				if (existing == null)
				{
					values.setValue(user, HomePageStore.U_USER);
					values.setValue(pCode, HomePageStore.U_PAGE);
				}
				values.setValue(pVariant, HomePageStore.U_VARIANT);
				values.setValue(Integer.valueOf(pBaseVersion), HomePageStore.U_BASE_VERSION);
				values.setValue(pBody, HomePageStore.U_BODY);
				values.setValue(new Date(), HomePageStore.UPDATED_ON);
				if (existing == null)
				{
					pContext.doCreateOccurrence(values, table);
				}
				else
				{
					pContext.doModifyContent(existing, values);
				}
			}
		});
		if (result.hasFailed())
		{
			throw OperationException.createError(result.getExceptionFullMessage(Locale.ENGLISH));
		}
	}

	/** Back to the page as designed: the session user's own version is deleted. */
	static void deleteMine(final Repository pRepository, final Session pSession, final String pCode) throws OperationException
	{
		final Adaptation existing = HomePageStore.findMine(pRepository, pSession, pCode);
		if (existing == null)
		{
			return;
		}
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, existing.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				pContext.doDelete(existing.getAdaptationName(), false);
			}
		});
		if (result.hasFailed())
		{
			throw OperationException.createError(result.getExceptionFullMessage(Locale.ENGLISH));
		}
	}

	private static Adaptation readDataset(final Repository pRepository)
	{
		final Adaptation dataset = HomePageStore.dataset(pRepository);
		try
		{
			return dataset == null || dataset.getSchemaNode().getNode(HomePageStore.READ_TABLE) == null ? null : dataset;
		}
		catch (final RuntimeException ex)
		{
			return null;
		}
	}

	/**
	 * Which of these announcements of this page the session's user marked as read: one lookup by primary key per
	 * announcement (a page has 20 at most). Empty when none, or when the table does not exist yet.
	 */
	static Set<String> readIds(final Repository pRepository, final Session pSession, final String pCode, final Set<String> pIds)
	{
		final Set<String> out = new HashSet<String>();
		final Adaptation dataset = HomePageStore.readDataset(pRepository);
		if (dataset == null || pCode == null || pSession.getUserReference() == null || pIds.isEmpty())
		{
			return out;
		}
		final String user = pSession.getUserReference().getUserId();
		final AdaptationTable table = dataset.getTable(HomePageStore.READ_TABLE);
		for (final String id : pIds)
		{
			try
			{
				if (table.lookupAdaptationByPrimaryKey(table.computePrimaryKey(new Object[] { user, pCode, id })) != null)
				{
					out.add(id);
				}
			}
			catch (final RuntimeException ex)
			{
				// an id that cannot be a key (too long): never read
			}
		}
		return out;
	}

	/**
	 * The session's user marks this announcement as read on these pages (the pages that carry the same announcement:
	 * one posted on every page is dismissed once): always the session's user, never another one.
	 */
	static void markRead(final Repository pRepository, final Session pSession, final List<String> pCodes, final String pId) throws OperationException
	{
		final Adaptation dataset = HomePageStore.readDataset(pRepository);
		if (dataset == null || pSession.getUserReference() == null)
		{
			throw OperationException.createError("The table " + HomePageStore.READ_TABLE.format() + " does not exist yet: restart EBX once after installing this version.");
		}
		final String user = pSession.getUserReference().getUserId();
		final AdaptationTable table = dataset.getTable(HomePageStore.READ_TABLE);
		final List<String> missing = new ArrayList<String>();
		for (final String code : pCodes)
		{
			if (table.lookupAdaptationByPrimaryKey(table.computePrimaryKey(new Object[] { user, code, pId })) == null && !missing.contains(code))
			{
				missing.add(code);
			}
		}
		if (missing.isEmpty())
		{
			return;
		}
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, dataset.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final Date now = new Date();
				for (final String code : missing)
				{
					final ValueContextForUpdate values = pContext.getContextForNewOccurrence(table);
					values.setValue(user, HomePageStore.U_USER);
					values.setValue(code, HomePageStore.U_PAGE);
					values.setValue(pId, HomePageStore.R_ANNOUNCEMENT);
					values.setValue(now, HomePageStore.R_READ_ON);
					pContext.doCreateOccurrence(values, table);
				}
			}
		});
		if (result.hasFailed())
		{
			throw OperationException.createError(result.getExceptionFullMessage(Locale.ENGLISH));
		}
	}

	/** The pages that carry this announcement: same id, same title and text (an id reused for another message does not count). */
	static List<String> pagesWith(final Repository pRepository, final String pCode, final JsonNode pAnn)
	{
		final List<String> out = new ArrayList<String>();
		out.add(pCode);
		for (final Adaptation row : HomePageStore.all(pRepository))
		{
			final String code = row.getString(HomePageStore.CODE);
			if (code.equals(pCode))
			{
				continue;
			}
			try
			{
				final JsonNode other = HomePageAnnouncements.find(LayoutStore.json().readTree(row.getString(HomePageStore.PAGE)), pAnn.path("id").asText());
				if (other != null && other.path("head").equals(pAnn.path("head")) && other.path("text").equals(pAnn.path("text")))
				{
					out.add(code);
				}
			}
			catch (final Exception ex)
			{
				// a page that cannot be read carries nothing
			}
		}
		return out;
	}

	/** Creates or updates a page; returns its new version. {@code pEditors}, {@code pDefault} null: left as they are. */
	static int save(final Repository pRepository, final Session pSession, final String pCode, final String pLabel, final String pPage, final String pEditors,
		final Boolean pDefault) throws OperationException
	{
		final Adaptation dataset = HomePageStore.dataset(pRepository);
		if (dataset == null)
		{
			throw OperationException.createError("The table " + HomePageStore.TABLE.format() + " does not exist yet: restart EBX once after installing this version.");
		}
		if (pCode == null || !pCode.matches(HomePageStore.CODE_PATTERN))
		{
			throw OperationException.createError("Invalid page code: " + pCode);
		}
		if (pPage != null && pPage.length() > HomePageStore.MAX_PAGE_CHARS)
		{
			throw OperationException.createError("The page is too big (" + pPage.length() / 1024 + " KB): use image URLs rather than imported images.");
		}
		final Adaptation existing = HomePageStore.find(pRepository, pCode);
		final int version = existing == null || existing.get(HomePageStore.VERSION) == null ? 1 : ((Integer) existing.get(HomePageStore.VERSION)).intValue() + 1;
		final String user = pSession.getUserReference() == null ? "" : pSession.getUserReference().getUserId();
		final AdaptationTable table = dataset.getTable(HomePageStore.TABLE);
		final List<Adaptation> others = Boolean.TRUE.equals(pDefault) ? HomePageStore.all(pRepository) : new ArrayList<Adaptation>();
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, dataset.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				// a single default page
				for (final Adaptation other : others)
				{
					if (!pCode.equals(other.getString(HomePageStore.CODE)) && Boolean.TRUE.equals(other.get(HomePageStore.IS_DEFAULT)))
					{
						final ValueContextForUpdate v = pContext.getContext(other.getAdaptationName());
						v.setValue(Boolean.FALSE, HomePageStore.IS_DEFAULT);
						pContext.doModifyContent(other, v);
					}
				}
				final ValueContextForUpdate values = existing == null ? pContext.getContextForNewOccurrence(table) : pContext.getContext(existing.getAdaptationName());
				if (existing == null)
				{
					values.setValue(pCode, HomePageStore.CODE);
				}
				if (pLabel != null)
				{
					values.setValue(pLabel.trim().isEmpty() ? pCode : pLabel.trim(), HomePageStore.LABEL);
				}
				if (pPage != null)
				{
					values.setValue(pPage, HomePageStore.PAGE);
				}
				if (pEditors != null)
				{
					values.setValue(pEditors.trim().isEmpty() ? null : pEditors.trim(), HomePageStore.EDITORS);
				}
				if (pDefault != null)
				{
					values.setValue(pDefault, HomePageStore.IS_DEFAULT);
				}
				else if (existing == null)
				{
					values.setValue(Boolean.FALSE, HomePageStore.IS_DEFAULT);
				}
				values.setValue(Integer.valueOf(version), HomePageStore.VERSION);
				values.setValue(user, HomePageStore.UPDATED_BY);
				values.setValue(new Date(), HomePageStore.UPDATED_ON);
				if (existing == null)
				{
					pContext.doCreateOccurrence(values, table);
				}
				else
				{
					pContext.doModifyContent(existing, values);
				}
			}
		});
		if (result.hasFailed())
		{
			throw OperationException.createError(result.getExceptionFullMessage(Locale.ENGLISH));
		}
		return version;
	}

	static void delete(final Repository pRepository, final Session pSession, final String pCode) throws OperationException
	{
		final Adaptation existing = HomePageStore.find(pRepository, pCode);
		if (existing == null)
		{
			return;
		}
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, existing.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				pContext.doDelete(existing.getAdaptationName(), false);
			}
		});
		if (result.hasFailed())
		{
			throw OperationException.createError(result.getExceptionFullMessage(Locale.ENGLISH));
		}
	}
}
