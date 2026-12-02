package com.on.ebx.layout.designer;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.LayoutPaths;
import com.on.ebx.layout.runtime.LayoutStore;
import com.onwbp.adaptation.Adaptation;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.ui.UIButtonSpecSubmit;
import com.orchestranetworks.ui.selection.DataspaceEntitySelection;
import com.orchestranetworks.userservice.UserService;
import com.orchestranetworks.userservice.UserServiceDisplayConfigurator;
import com.orchestranetworks.userservice.UserServiceEvent;
import com.orchestranetworks.userservice.UserServiceEventContext;
import com.orchestranetworks.userservice.UserServiceEventOutcome;
import com.orchestranetworks.userservice.UserServiceObjectContextBuilder;
import com.orchestranetworks.userservice.UserServicePane;
import com.orchestranetworks.userservice.UserServicePaneContext;
import com.orchestranetworks.userservice.UserServicePaneWriter;
import com.orchestranetworks.userservice.UserServiceProcessEventOutcomeContext;
import com.orchestranetworks.userservice.UserServiceSetupDisplayContext;
import com.orchestranetworks.userservice.UserServiceSetupObjectContext;
import com.orchestranetworks.userservice.UserServiceValidateContext;

/**
 * The home page and its builder, one screen. The page itself is {@code www/homepage.js}, fed with one JSON object: it
 * draws the page for every user and, for an editor, the builder (palette of components, canvas, inspector) with the
 * Layout Designer's look ({@code designer.css}). The builder posts through EBX's own form, like the designer: hidden
 * fields, then a click on a hidden submit button — a page of any size goes through with the user's session.
 */
public final class HomePageUserService implements UserService<DataspaceEntitySelection>
{
	static final String SUBMIT_ID = "hpSubmit";

	private boolean initialized;
	/** The page shown: from the perspective action's parameter at the first display, then from the builder's choices. */
	private String code;
	/** What the next display opens: "view", "edit" (the page, for its editors) or "personal" (the user's own page). */
	private String mode = "view";
	/** The user's own page posted but not saved (failure, or "Refresh the data" in the personal builder). */
	private String personalDraft;
	/** A page posted but not saved (the save failed, or the builder asked for its data): given back to the builder. */
	private String draft;
	private String draftLabel;
	/** The draft comes from "Refresh the data", not from a failure. */
	private boolean preview;
	private String notice;
	/** The first task of a request the user just launched from a "Start a request" block: the page opens it. */
	private String launched;
	private boolean noticeError;

	@Override
	public void setupObjectContext(final UserServiceSetupObjectContext<DataspaceEntitySelection> pContext, final UserServiceObjectContextBuilder pBuilder)
	{
		// runs at every request, after the event of a postback: the URL parameter is read once only
		if (this.initialized)
		{
			return;
		}
		this.initialized = true;
		final String p = pContext.getParameter(HomePageServiceDeclaration.PAGE_PARAM);
		this.code = p == null || p.trim().isEmpty() ? null : p.trim();
	}

	@Override
	public void setupDisplay(final UserServiceSetupDisplayContext<DataspaceEntitySelection> pContext, final UserServiceDisplayConfigurator pConfigurator)
	{
		final Session session = pContext.getSession();
		final Locale locale = session.getLocale();
		final Repository repository = pContext.getRepository();
		final Adaptation row = HomePageStore.resolve(repository, this.code);
		final boolean canEdit = HomePageStore.canEdit(session, row);
		final JsonNode rowBody = row == null ? null : HomePageUserService.parse(row.getString(HomePageStore.PAGE));
		// a user who may keep their own version of the page posts it the same way as an editor posts the page; so does a
		// user who may mark an announcement as read
		final boolean canPost = canEdit || row != null && session.getUserReference() != null && (HomePageStore.personalAllowed(rowBody) || HomePageLaunch.anyIn(rowBody)
			|| HomePageAnnouncements.anyDismissible(rowBody, System.currentTimeMillis(), TimeZone.getDefault(), r -> HomePageStore.hasRole(session, r)));
		pConfigurator.setTitle(row == null ? Messages.get(locale, "homepage.label") : HomePageUserService.nonEmpty(row.getString(HomePageStore.LABEL), Messages.get(locale, "homepage.label")));
		pConfigurator.setDetectionOfLostModificationDisabled(true);
		if (canPost)
		{
			final UIButtonSpecSubmit submit = pConfigurator.newSubmitButton(Messages.get(locale, "homepage.save"), new UserServiceEvent()
			{
				@Override
				public UserServiceEventOutcome processEvent(final UserServiceEventContext pEventContext)
				{
					HomePageUserService.this.handle(pEventContext);
					return null;
				}
			});
			submit.setId(HomePageUserService.SUBMIT_ID);
			pConfigurator.setLeftButtons(submit);
		}
		pConfigurator.setContent(new UserServicePane()
		{
			@Override
			public void writePane(final UserServicePaneContext pPaneContext, final UserServicePaneWriter pWriter)
			{
				HomePageUserService.this.write(pWriter, repository, session, row, canEdit, canPost);
			}
		});
	}

	private void write(final UserServicePaneWriter pWriter, final Repository pRepository, final Session pSession, final Adaptation pRow, final boolean pCanEdit,
		final boolean pCanPost)
	{
		final Locale locale = pSession.getLocale();
		String boot;
		try
		{
			boot = LayoutStore.json().writeValueAsString(this.boot(pRepository, pSession, pRow, pCanEdit));
		}
		catch (final Exception ex)
		{
			LoggingCategory.getKernel().error("[layout-designer] home page not built: " + ex, ex);
			// the exception is in the log; its text is shown to those who build the page only
			pWriter.add("<p style=\"padding:16px;color:#C73200\">").add(HomePageUserService.esc(pCanEdit ? ex.toString() : Messages.get(locale, "homepage.unavailable"))).add("</p>");
			return;
		}
		this.notice = null;
		this.launched = null;
		this.draft = null;
		this.draftLabel = null;
		this.preview = false;
		this.personalDraft = null;
		final String base = "/" + LayoutPaths.MODULE_NAME + "/www/";
		if (pCanPost)
		{
			// the builder's frame is the designer's
			pWriter.add("<link rel=\"stylesheet\" href=\"").add(base).add("designer.css?v=").add(DesignerUserService.ASSET_VERSION).add("\">");
			pWriter.add("<style>#").add(HomePageUserService.SUBMIT_ID).add("{display:none!important}</style>");
			pWriter.add("<input type=\"hidden\" name=\"hpAction\" id=\"hpAction\" value=\"\">");
			pWriter.add("<input type=\"hidden\" name=\"hpTarget\" id=\"hpTarget\" value=\"\">");
			pWriter.add("<input type=\"hidden\" name=\"hpLabel\" id=\"hpLabel\" value=\"\">");
			pWriter.add("<input type=\"hidden\" name=\"hpEditors\" id=\"hpEditors\" value=\"\">");
			pWriter.add("<input type=\"hidden\" name=\"hpDefault\" id=\"hpDefault\" value=\"\">");
			pWriter.add("<input type=\"hidden\" name=\"hpBody\" id=\"hpBody\" value=\"\">");
		}
		pWriter.add("<link rel=\"stylesheet\" href=\"").add(base).add("homepage.css?v=").add(DesignerUserService.ASSET_VERSION).add("\">");
		pWriter.add("<div id=\"hp-app\"><noscript>").add(HomePageUserService.esc(Messages.get(locale, "homepage.noscript"))).add("</noscript></div>");
		// JSON inside a script: no "</", no line separators
		final String safe = boot.replace("</", "<\\/").replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
		pWriter.addJS_cr("window.HP_BOOT=" + safe + ";");
		pWriter.addJS_cr("(function(){var s=document.createElement('script');s.src='" + base + "homepage.js?v=" + DesignerUserService.ASSET_VERSION
			+ "';document.body.appendChild(s);})();");
	}

	private ObjectNode boot(final Repository pRepository, final Session pSession, final Adaptation pRow, final boolean pCanEdit) throws Exception
	{
		final Locale locale = pSession.getLocale();
		final ObjectNode out = LayoutStore.json().createObjectNode();
		final List<Locale> locales = pRepository.getLocales();
		final ArrayNode loc = out.putArray("locales");
		for (final Locale l : locales)
		{
			loc.add(l.toLanguageTag());
		}
		out.put("defaultLocale", pRepository.getDefaultLocale().toLanguageTag());
		out.put("userLocale", HomePageUserService.closest(locale, locales).toLanguageTag());
		out.put("installed", HomePageStore.dataset(pRepository) != null);
		out.put("canEdit", pCanEdit);
		out.put("canManage", HomePageStore.canManage(pSession));
		out.put("editing", pCanEdit && "edit".equals(this.mode));
		out.put("base", "/" + LayoutPaths.MODULE_NAME + "/www/");
		final ObjectNode user = out.putObject("user");
		final String login = pSession.getUserReference() == null ? "" : pSession.getUserReference().getUserId();
		user.put("login", login);
		String name = login;
		try
		{
			name = HomePageUserService.nonEmpty(pSession.getDirectory().displayUser(pSession.getUserReference(), locale), login);
		}
		catch (final RuntimeException ex)
		{
			// a directory that cannot display the user
		}
		if (name.startsWith("null "))
		{
			name = name.substring(5).trim();
		}
		user.put("name", name);
		if (this.notice != null)
		{
			out.put("notice", this.notice);
			out.put("noticeError", this.noticeError);
		}
		if (this.launched != null)
		{
			out.put("launched", this.launched);
		}

		// the builder's material (every variant, the list of pages, the roles, the catalogue of tables) is read when the
		// builder opens, not at each display of the page by one of its editors
		final boolean full = pCanEdit && (pRow == null || "edit".equals(this.mode) || this.draft != null);
		out.put("full", full);

		// the page
		final ObjectNode page = out.putObject("page");
		JsonNode body = null;
		int version = 0;
		if (pRow != null)
		{
			version = pRow.get(HomePageStore.VERSION) == null ? 0 : ((Integer) pRow.get(HomePageStore.VERSION)).intValue();
			page.put("code", pRow.getString(HomePageStore.CODE));
			page.put("label", pRow.getString(HomePageStore.LABEL));
			page.put("isDefault", Boolean.TRUE.equals(pRow.get(HomePageStore.IS_DEFAULT)));
			page.put("editors", pRow.getString(HomePageStore.EDITORS));
			page.put("version", version);
			page.put("updatedBy", pRow.getString(HomePageStore.UPDATED_BY));
			final Object on = pRow.get(HomePageStore.UPDATED_ON);
			page.put("updatedOn", on instanceof Date ? new SimpleDateFormat("yyyy-MM-dd HH:mm").format((Date) on) : "");
			body = HomePageUserService.parse(pRow.getString(HomePageStore.PAGE));
		}
		else if (this.code != null)
		{
			page.put("missing", this.code);
		}
		if (pCanEdit && this.draft != null)
		{
			final JsonNode d = HomePageUserService.parse(this.draft);
			if (d != null)
			{
				body = d;
				out.put(this.preview ? "preview" : "draft", true);
				if (this.draftLabel != null)
				{
					out.put("draftLabel", this.draftLabel);
				}
			}
		}
		// the announcements of the page, at the top of every version of it (personal pages included): those this user
		// sees now and has not marked as read; in the builder's preview, those of the page being edited
		final long now = System.currentTimeMillis();
		final Set<String> read = pRow == null ? new HashSet<String>()
			: HomePageStore.readIds(pRepository, pSession, pRow.getString(HomePageStore.CODE), HomePageAnnouncements.ids(body));
		out.set("announcements", HomePageAnnouncements.active(body, now, TimeZone.getDefault(), r -> HomePageStore.hasRole(pSession, r), read));
		out.put("timeZone", TimeZone.getDefault().getID());
		final boolean personal = pRow != null && pSession.getUserReference() != null && HomePageStore.personalAllowed(body);
		out.put("personal", personal);
		out.put("mode", "edit".equals(this.mode) && pCanEdit || "personal".equals(this.mode) && personal ? this.mode : "view");
		final ObjectNode data = LayoutStore.json().createObjectNode();
		if (body instanceof ObjectNode)
		{
			// the version this user gets: the first variant of one of their roles, else the standard page
			final ObjectNode base = HomePageStore.variantFor(body, pSession);
			HomePageStore.stripHidden(base, pSession);
			out.put("variantId", base.path("id").asText("std"));
			if (base.has("name"))
			{
				out.set("variantName", base.get("name"));
			}
			// the user's own page, when the page lets users personalise it
			JsonNode mine = null;
			if (personal)
			{
				final Adaptation mineRow = HomePageStore.findMine(pRepository, pSession, pRow.getString(HomePageStore.CODE));
				if (mineRow != null)
				{
					mine = HomePageUserService.parse(mineRow.getString(HomePageStore.U_BODY));
					final Object bv = mineRow.get(HomePageStore.U_BASE_VERSION);
					out.put("hasMine", mine instanceof ObjectNode);
					out.put("baseChanged", bv instanceof Integer && ((Integer) bv).intValue() < version
						|| !base.path("id").asText("std").equals(mineRow.getString(HomePageStore.U_VARIANT)));
				}
				if (this.personalDraft != null)
				{
					final JsonNode d = HomePageUserService.parse(this.personalDraft);
					if (d instanceof ObjectNode)
					{
						out.put("personalDraft", true);
						out.put(this.preview ? "preview" : "draft", true);
						out.set("mine", d);
						data.setAll(HomePageData.compute(pRepository, pSession, d, pCanEdit));
					}
				}
				else if (mine instanceof ObjectNode)
				{
					out.set("mine", mine);
				}
				out.set("baseView", base);
			}
			final ObjectNode view = mine instanceof ObjectNode ? (ObjectNode) mine.deepCopy() : base.deepCopy();
			HomePageStore.stripHidden(view, pSession);
			out.put("viewKind", mine instanceof ObjectNode ? "personal" : "std".equals(base.path("id").asText("std")) ? "standard" : "variant");
			out.set("view", view);
			// the whole page, with every variant: for its editors only, when the builder opens
			if (full)
			{
				page.set("body", body);
			}
			// the records, counts and quality indicators shown, read with the user's session: every variant for the
			// builder, else the one version this user gets (once)
			final ObjectNode computed = full ? HomePageData.compute(pRepository, pSession, body, true) : LayoutStore.json().createObjectNode();
			if (!full || mine instanceof ObjectNode)
			{
				computed.setAll(HomePageData.compute(pRepository, pSession, view, pCanEdit));
			}
			computed.setAll(data);
			data.setAll(computed);
		}
		out.set("data", data);
		// the roles the page names, held by this user ("visible for" in the preview)
		final ArrayNode mine = out.putArray("myRoles");
		for (final String r : HomePageStore.rolesOf(body))
		{
			if (HomePageStore.hasRole(pSession, r))
			{
				mine.add(r);
			}
		}

		if (full)
		{
			final ArrayNode pages = out.putArray("pages");
			for (final Adaptation r : HomePageStore.all(pRepository))
			{
				final ObjectNode p = pages.addObject();
				p.put("code", r.getString(HomePageStore.CODE));
				p.put("label", r.getString(HomePageStore.LABEL));
				p.put("isDefault", Boolean.TRUE.equals(r.get(HomePageStore.IS_DEFAULT)));
			}
			try
			{
				out.set("directory", DirectoryRoles.export(pRepository, pSession, locale));
			}
			catch (final RuntimeException ex)
			{
				// no role list: typed role names
			}
			try
			{
				out.set("catalog", HomePageData.catalogue(pRepository, pSession));
			}
			catch (final RuntimeException ex)
			{
				// no pickers: typed names
			}
			try
			{
				out.set("workflows", HomePageTasks.publications(pRepository, pSession, locale));
			}
			catch (final RuntimeException ex)
			{
				// no picker: typed publication names
			}
			try
			{
				// the explorers a search or suspects block may open: [{id, l, t, tiles}] (t = the table path)
				final ArrayNode explorers = out.putArray("explorers");
				for (final com.on.ebx.layout.explorer.ExplorerStore.Row r : com.on.ebx.layout.explorer.ExplorerStore.list(pRepository, null, null))
				{
					if (r.active)
					{
						final com.fasterxml.jackson.databind.node.ObjectNode x = explorers.addObject().put("id", r.id).put("l", r.label == null ? "#" + r.id : r.label).put("t", r.table);
						if (r.json != null)
						{
							x.set("tiles", HomePageBlocks.explorerTiles(r.json, locale));
						}
					}
				}
			}
			catch (final RuntimeException ex)
			{
				// no picker: a typed id
			}
			try
			{
				// blocks of other modules (HomeComponents of the shared runtime)
				out.set("components", HomePageExt.palette(locale));
			}
			catch (final RuntimeException | LinkageError ex)
			{
				// an older runtime jar in the server's lib: no such blocks
			}
			out.put("serviceKey", LayoutPaths.MODULE_NAME + "@" + HomePageServiceDeclaration.SERVICE_NAME);
			out.put("pageParam", HomePageServiceDeclaration.PAGE_PARAM);
		}
		return out;
	}

	void handle(final UserServiceEventContext pContext)
	{
		final Session session = pContext.getSession();
		final Locale locale = session.getLocale();
		final Repository repository = pContext.getRepository();
		final String action = HomePageUserService.param(pContext, "hpAction");
		final String target = HomePageUserService.param(pContext, "hpTarget");
		final String label = HomePageUserService.param(pContext, "hpLabel");
		final String editors = HomePageUserService.param(pContext, "hpEditors");
		final String isDefault = HomePageUserService.param(pContext, "hpDefault");
		final String body = HomePageUserService.param(pContext, "hpBody");
		this.mode = "edit";
		try
		{
			if ("open".equals(action))
			{
				this.code = target.isEmpty() ? null : target;
				return;
			}
			if ("leave".equals(action))
			{
				this.mode = "view";
				return;
			}
			if ("edit".equals(action))
			{
				// "Edit the page": the next display carries the builder's material (for an editor; ignored otherwise)
				return;
			}
			// "Got it" on an announcement: any user who sees it, unless the page says it may not be dismissed
			if ("readAnnouncement".equals(action))
			{
				this.mode = "view";
				final Adaptation row = HomePageStore.resolve(repository, this.code);
				final JsonNode ann = row == null ? null : HomePageAnnouncements.find(HomePageUserService.parse(row.getString(HomePageStore.PAGE)), target);
				if (ann != null && HomePageAnnouncements.dismissible(ann))
				{
					HomePageStore.markRead(repository, session, HomePageStore.pagesWith(repository, row.getString(HomePageStore.CODE), ann), target);
				}
				return;
			}
			// "Start a request": any user, for a workflow a block of the page (or of their own page) offers; EBX checks the rest
			if ("launch".equals(action))
			{
				this.mode = "view";
				final Adaptation row = HomePageStore.resolve(repository, this.code);
				final JsonNode rowBody = row == null ? null : HomePageUserService.parse(row.getString(HomePageStore.PAGE));
				final Adaptation mineRow = row == null || session.getUserReference() == null ? null
					: HomePageStore.findMine(repository, session, row.getString(HomePageStore.CODE));
				final JsonNode mineBody = mineRow == null ? null : HomePageUserService.parse(mineRow.getString(HomePageStore.U_BODY));
				if (target.isEmpty() || !HomePageLaunch.offers(rowBody, target) && !(HomePageStore.personalAllowed(rowBody) && HomePageLaunch.offers(mineBody, target)))
				{
					this.notice(Messages.get(locale, "homepage.launchDenied"), true);
					return;
				}
				try
				{
					final HomePageLaunch.Launched done = HomePageLaunch.launch(pContext, session, target, locale);
					if (done.workItem != null)
					{
						this.launched = done.workItem;
					}
					else
					{
						this.notice(Messages.get(locale, "homepage.launched", done.label), false);
					}
				}
				catch (final Exception ex)
				{
					final String m = String.valueOf(ex.getMessage());
					LoggingCategory.getKernel().info("[layout-designer] home page launch of " + target + " refused: " + ex);
					this.notice("denied".equals(m) ? Messages.get(locale, "homepage.launchDenied") : Messages.get(locale, "homepage.launchFailed", m), true);
				}
				return;
			}
			// the user's own page: any user, when the page lets users personalise it
			if (action.endsWith("Personal"))
			{
				this.mode = "personal";
				final Adaptation row = HomePageStore.resolve(repository, this.code);
				final JsonNode rowBody = row == null ? null : HomePageUserService.parse(row.getString(HomePageStore.PAGE));
				if (row == null || !HomePageStore.personalAllowed(rowBody))
				{
					this.notice(Messages.get(locale, "homepage.denied"), true);
					this.mode = "view";
					return;
				}
				final String rowCode = row.getString(HomePageStore.CODE);
				if ("previewPersonal".equals(action))
				{
					LayoutStore.json().readTree(body);
					this.personalDraft = body;
					this.preview = true;
					return;
				}
				if ("savePersonal".equals(action))
				{
					LayoutStore.json().readTree(body);
					final int version = row.get(HomePageStore.VERSION) == null ? 0 : ((Integer) row.get(HomePageStore.VERSION)).intValue();
					HomePageStore.saveMine(repository, session, rowCode, HomePageStore.variantFor(rowBody, session).path("id").asText("std"), version, body);
					this.mode = "view";
					this.notice(Messages.get(locale, "homepage.personalSaved"), false);
					return;
				}
				if ("resetPersonal".equals(action))
				{
					HomePageStore.deleteMine(repository, session, rowCode);
					this.mode = "view";
					this.notice(Messages.get(locale, "homepage.personalReset"), false);
					return;
				}
				return;
			}
			if ("preview".equals(action))
			{
				if (!HomePageStore.canEdit(session, HomePageStore.resolve(repository, this.code)))
				{
					this.notice(Messages.get(locale, "homepage.denied"), true);
					this.mode = "view";
					return;
				}
				// "Refresh the data": the page as it stands in the builder, not saved, drawn again with its data
				LayoutStore.json().readTree(body);
				this.draft = body;
				this.draftLabel = label;
				this.preview = true;
				return;
			}
			final Adaptation existing = HomePageStore.find(repository, target);
			if ("save".equals(action))
			{
				if (existing == null ? !HomePageStore.canManage(session) : !HomePageStore.canEdit(session, existing))
				{
					this.notice(Messages.get(locale, "homepage.denied"), true);
					return;
				}
				HomePageUserService.checkAnnouncements(body);
				// editors and the default flag: administrators only
				final boolean manage = HomePageStore.canManage(session);
				final int version = HomePageStore.save(repository, session, target, label, body, manage ? editors : null,
					manage && !isDefault.isEmpty() ? Boolean.valueOf("true".equals(isDefault)) : null);
				this.code = target;
				this.notice(Messages.get(locale, "homepage.saved", Integer.valueOf(version)), false);
				return;
			}
			if (!HomePageStore.canManage(session))
			{
				this.notice(Messages.get(locale, "homepage.denied"), true);
				return;
			}
			if ("create".equals(action))
			{
				if (existing != null)
				{
					this.notice(Messages.get(locale, "homepage.exists", target), true);
					return;
				}
				HomePageUserService.checkAnnouncements(body);
				HomePageStore.save(repository, session, target, label, body, editors, Boolean.valueOf(HomePageStore.all(repository).isEmpty()));
				this.code = target;
				this.notice(Messages.get(locale, "homepage.created", label.isEmpty() ? target : label), false);
				return;
			}
			if ("delete".equals(action))
			{
				HomePageStore.delete(repository, session, target);
				this.code = null;
				this.notice(Messages.get(locale, "homepage.deleted", target), false);
			}
		}
		catch (final Exception ex)
		{
			LoggingCategory.getKernel().error("[layout-designer] home page action " + action + " failed: " + ex, ex);
			if ("personal".equals(this.mode))
			{
				this.personalDraft = body.isEmpty() ? null : body;
			}
			else
			{
				this.draft = body.isEmpty() ? null : body;
			}
			this.notice(Messages.get(locale, "homepage.saveFailed", ex.getMessage()), true);
		}
	}

	/** A page whose announcements are malformed is not saved: the first problems are the message (the draft is kept). */
	static void checkAnnouncements(final String pBody) throws Exception
	{
		final JsonNode body = LayoutStore.json().readTree(pBody);
		final List<String> problems = HomePageAnnouncements.problems(body == null ? null : body.get(HomePageAnnouncements.KEY), TimeZone.getDefault());
		if (!problems.isEmpty())
		{
			throw new IllegalArgumentException(String.join("; ", problems.subList(0, Math.min(3, problems.size()))));
		}
	}

	private void notice(final String pText, final boolean pError)
	{
		this.notice = pText;
		this.noticeError = pError;
	}

	private static JsonNode parse(final String pText)
	{
		if (pText == null || pText.trim().isEmpty())
		{
			return null;
		}
		try
		{
			return LayoutStore.json().readTree(pText);
		}
		catch (final Exception ex)
		{
			return null;
		}
	}

	private static Locale closest(final Locale pLocale, final List<Locale> pLocales)
	{
		if (pLocales.isEmpty())
		{
			return pLocale == null ? Locale.ENGLISH : pLocale;
		}
		if (pLocale != null)
		{
			for (final Locale l : pLocales)
			{
				if (l.equals(pLocale))
				{
					return l;
				}
			}
			for (final Locale l : pLocales)
			{
				if (l.getLanguage().equals(pLocale.getLanguage()))
				{
					return l;
				}
			}
		}
		return pLocales.get(0);
	}

	private static String param(final UserServiceEventContext pContext, final String pName)
	{
		final String v = pContext.getParameter(pName);
		return v == null ? "" : v;
	}

	private static String nonEmpty(final String pValue, final String pDefault)
	{
		return pValue == null || pValue.trim().isEmpty() ? pDefault : pValue;
	}

	static String esc(final String s)
	{
		return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

	@Override
	public void validate(final UserServiceValidateContext<DataspaceEntitySelection> pContext)
	{
		// handle() reports its own errors
	}

	@Override
	public UserServiceEventOutcome processEventOutcome(final UserServiceProcessEventOutcomeContext<DataspaceEntitySelection> pContext, final UserServiceEventOutcome pOutcome)
	{
		return pOutcome;
	}
}
