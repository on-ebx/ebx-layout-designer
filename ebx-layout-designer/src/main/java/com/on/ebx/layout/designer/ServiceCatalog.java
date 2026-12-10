package com.on.ebx.layout.designer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.service.ValueContextForUpdate;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Session;

/**
 * 1.37.0: every module service EBX knows, with its label, for the explorer's automatic Actions menu. The list is the
 * one a perspective action offers ({@code ebx-manager} {@code /domain/menuItem/action/serviceKey}, a dynamic
 * enumeration of what the modules registered): read with the public {@link SchemaNode#getEnumerationList} on an unsaved
 * row template, nothing written. Read with the module's own session and kept ten minutes per locale; which entries a
 * user sees is decided per table and per user by {@code SessionPermissions.getTableActionPermissionForService}.
 */
final class ServiceCatalog
{
	private static final long KEEP_MS = 10 * 60 * 1000L;
	private static final HomeKey MANAGER_HOME = HomeKey.forBranchName("ebx-manager");
	private static final AdaptationName MANAGER_ROOT = AdaptationName.forName("ebx-manager");
	private static final Path MENU_ITEM = Path.parse("/domain/menuItem");
	private static final Path SERVICE_KEY = Path.parse("./action/serviceKey");
	private static final Map<String, Object[]> CACHE = new ConcurrentHashMap<String, Object[]>();
	private static volatile Session system;

	private ServiceCatalog()
	{
	}

	/** The module's own session (repository startup): the catalogue is the same for everyone, the permissions are not. */
	static void setSession(final Session pSession)
	{
		ServiceCatalog.system = pSession;
	}

	/** Key and label of each module service EBX knows; empty when the catalogue cannot be read (the menu then holds EBX's own services only). */
	static List<String[]> moduleServices(final Repository pRepository, final Locale pLocale)
	{
		final String k = pLocale.toLanguageTag();
		final Object[] kept = ServiceCatalog.CACHE.get(k);
		if (kept != null && System.currentTimeMillis() - ((Long) kept[0]).longValue() < ServiceCatalog.KEEP_MS)
		{
			@SuppressWarnings("unchecked")
			final List<String[]> list = (List<String[]>) kept[1];
			return list;
		}
		final List<String[]> list = ServiceCatalog.read(pRepository, pLocale);
		if (list != null)
		{
			ServiceCatalog.CACHE.put(k, new Object[] { Long.valueOf(System.currentTimeMillis()), Collections.unmodifiableList(list) });
			return list;
		}
		return kept == null ? Collections.<String[]>emptyList() : ServiceCatalog.cached(kept);
	}

	@SuppressWarnings("unchecked")
	private static List<String[]> cached(final Object[] pKept)
	{
		return (List<String[]>) pKept[1];
	}

	private static List<String[]> read(final Repository pRepository, final Locale pLocale)
	{
		final Session session = ServiceCatalog.system;
		final AdaptationHome home = pRepository.lookupHome(ServiceCatalog.MANAGER_HOME);
		final Adaptation root = home == null ? null : home.findAdaptationOrNull(ServiceCatalog.MANAGER_ROOT);
		if (session == null || root == null)
		{
			return null;
		}
		final List<String[]> out = new ArrayList<String[]>();
		try
		{
			final ProcedureResult r = ProgrammaticService.createForSession(session, home).execute(new Procedure()
			{
				@Override
				public void execute(final com.orchestranetworks.service.ProcedureContext pContext) throws Exception
				{
					final AdaptationTable items = root.getTable(ServiceCatalog.MENU_ITEM);
					// an unsaved row template: the enumeration depends on what is registered, not on the row
					final ValueContextForUpdate template = pContext.getContextForNewOccurrence(items);
					final SchemaNode node = template.getNode(ServiceCatalog.SERVICE_KEY);
					final List<Object> values = node == null ? null : node.getEnumerationList(template);
					for (final Object v : values == null ? Collections.emptyList() : values)
					{
						out.add(new String[] { String.valueOf(v), node.displayOccurrence(v, true, template, pLocale) });
					}
				}
			});
			if (r.hasFailed())
			{
				LoggingCategory.getKernel().warn("[layout-designer] explorer: the services EBX knows could not be read: " + r.getExceptionFullMessage(Locale.ENGLISH));
				return null;
			}
			return out;
		}
		catch (final RuntimeException ex)
		{
			LoggingCategory.getKernel().warn("[layout-designer] explorer: the services EBX knows could not be read: " + ex);
			return null;
		}
	}
}
