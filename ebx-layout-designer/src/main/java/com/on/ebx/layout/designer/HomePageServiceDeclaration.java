package com.on.ebx.layout.designer;

import com.orchestranetworks.schema.types.dataspace.DataspaceSet;
import com.orchestranetworks.service.ServiceKey;
import com.orchestranetworks.ui.selection.DataspaceEntitySelection;
import com.orchestranetworks.userservice.UserService;
import com.orchestranetworks.userservice.declaration.ActivationContextOnDataspace;
import com.orchestranetworks.userservice.declaration.UserServiceDeclaration;
import com.orchestranetworks.userservice.declaration.UserServicePropertiesDefinitionContext;
import com.orchestranetworks.userservice.declaration.WebComponentDeclarationContext;

/**
 * "Home page": a page built from a catalogue of components (texts, images, photos, banners, shortcuts, external
 * content…), laid out by drag and drop with the Layout Designer's look, meant for a perspective action. Every user may
 * open it; administrators and the page's editor roles may edit it in place.
 * <p>
 * Perspective action: service {@code ebx-layout-designer@HomePage}, any dataspace the users can open (Reference), and
 * the parameter {@code hpPage} = the code of the page (empty: the page marked as default). Registered from the module
 * registration: a change here needs a server restart.
 */
public final class HomePageServiceDeclaration implements UserServiceDeclaration.OnDataspace
{
	public static final String SERVICE_NAME = "HomePage";
	public static final String PAGE_PARAM = "hpPage";

	private final ServiceKey serviceKey;

	public HomePageServiceDeclaration(final String pModuleName)
	{
		this.serviceKey = ServiceKey.forModuleServiceName(pModuleName, HomePageServiceDeclaration.SERVICE_NAME);
	}

	@Override
	public ServiceKey getServiceKey()
	{
		return this.serviceKey;
	}

	@Override
	public UserService<DataspaceEntitySelection> createUserService()
	{
		return new HomePageUserService();
	}

	@Override
	public void defineActivation(final ActivationContextOnDataspace pContext)
	{
		// the page does not depend on the dataspace: offered on every open dataspace, for everybody
		pContext.includeAllDataspaces(DataspaceSet.DataspaceType.BRANCH);
	}

	@Override
	public void defineProperties(final UserServicePropertiesDefinitionContext pContext)
	{
		pContext.setLabel(Messages.info("homepage.label"));
		pContext.setDescription(Messages.info("homepage.description"));
	}

	@Override
	public void declareWebComponent(final WebComponentDeclarationContext pContext)
	{
		pContext.setAvailableAsPerspectiveAction(true);
		pContext.setAvailableAsToolbarAction(false);
		pContext.addInputParameter(HomePageServiceDeclaration.PAGE_PARAM, Messages.info("homepage.param"), Messages.info("homepage.paramDescription"));
	}
}
