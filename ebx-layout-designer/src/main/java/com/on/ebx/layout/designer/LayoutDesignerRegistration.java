package com.on.ebx.layout.designer;

import jakarta.servlet.annotation.WebListener;

import com.orchestranetworks.module.ModuleContextOnRepositoryStartup;
import com.orchestranetworks.module.ModuleRegistrationListener;
import com.orchestranetworks.module.ModuleServiceRegistrationContext;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.OperationException;

/** Registers the module: its dataset and its promotion provider at repository startup, the "Design the record form", "Record form layouts", "About", "Arrange my form", "Explorer", "Design the explorer" and "Home page" services. */
@WebListener
public final class LayoutDesignerRegistration extends ModuleRegistrationListener
{
	/** The Actions submenu that holds this module's services. */
	public static final com.orchestranetworks.service.ServiceGroupKey SERVICE_GROUP = com.orchestranetworks.service.ServiceGroupKey.forServiceGroupInModule("ebx-layout-designer", "LayoutDesigner");

	@Override
	public void handleRepositoryStartup(final ModuleContextOnRepositoryStartup pContext) throws OperationException
	{
		super.handleRepositoryStartup(pContext);
		// the kernel log: a module's own logging category is written nowhere on a default installation
		Installer.install(pContext.getRepository(), pContext.createSystemUserSession("layout-designer"), pContext.getModuleName(), LoggingCategory.getKernel());
		// the explorer's automatic Actions menu reads the services EBX knows with the module's own EBX session (1.37.0)
		ServiceCatalog.setSession(pContext.createSystemUserSession("layout-designer-services"));
		// promotion between environments (contract ebx-promotion.provider 1.0.0, hosted by ebx-connectors' screens)
		if (PromotionProvider.enabled())
		{
			try
			{
				PromotionProvider.register();
				LoggingCategory.getKernel().info("[layout-designer] promotion provider registered: " + PromotionProvider.OBJECT_NAME);
			}
			catch (final RuntimeException ex)
			{
				LoggingCategory.getKernel().error("[layout-designer] promotion provider not registered: " + ex.getMessage());
			}
		}
	}

	/**
	 * Stops the explorer's thread pool (L2-18) and the home pages' one. Called after the web application is stopped: no class that was not loaded
	 * yet may be needed here (no lambda, no anonymous class), and a class that cannot load means the pool never started.
	 */
	@Override
	public void handleRepositoryShutdown()
	{
		try
		{
			com.on.ebx.layout.explorer.Engine.shutdown();
		}
		catch (final LinkageError ex)
		{
			// the explorer was never used in this run, or its class loader is already stopped: there is no pool to stop
			ex.getClass();
		}
		try
		{
			// a stale registration would pin this module's stopped class loader
			PromotionProvider.unregister();
		}
		catch (final LinkageError ex)
		{
			// never registered in this run (switched off, or the class cannot load any more): nothing to unregister
			ex.getClass();
		}
		try
		{
			HomePagePool.shutdown();
		}
		catch (final LinkageError ex)
		{
			// no home page was drawn in this run: there is no pool to stop
			ex.getClass();
		}
		super.handleRepositoryShutdown();
	}

	@Override
	public void handleServiceRegistration(final ModuleServiceRegistrationContext pContext)
	{
		super.handleServiceRegistration(pContext);
		// one submenu per module in the Actions menus of business tables, registered before the services that use it
		final com.onwbp.base.text.UserMessageString groupLabel = new com.onwbp.base.text.UserMessageString();
		groupLabel.setString(java.util.Locale.FRENCH, "Layout Designer");
		groupLabel.setStringForDefault("Layout Designer");
		final com.onwbp.base.text.UserMessageString groupDescription = new com.onwbp.base.text.UserMessageString();
		groupDescription.setString(java.util.Locale.FRENCH, "Fiches, explorateurs et leur conception.");
		groupDescription.setStringForDefault("Record forms, explorers and their design.");
		pContext.registerServiceGroup(SERVICE_GROUP, groupLabel, groupDescription);
		pContext.registerUserService(new DesignerServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new LayoutsHomeServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new AboutServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new PersonalizeServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new GridServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new ActionServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new ExplorerServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new ExplorerDesignerServiceDeclaration(pContext.getModuleName()));
		pContext.registerUserService(new HomePageServiceDeclaration(pContext.getModuleName()));
	}
}
