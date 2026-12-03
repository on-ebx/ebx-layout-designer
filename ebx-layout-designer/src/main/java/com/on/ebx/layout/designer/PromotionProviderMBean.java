package com.on.ebx.layout.designer;

/**
 * The management interface of {@link PromotionProvider}, contract {@code ebx-promotion.provider} 1.0.0 (ebx-connectors
 * {@code docs/PROMOTION.md}): JDK types only, so the module that hosts the promotion screens calls it through the platform
 * MBean server by reflection, without sharing a class of this module.
 */
public interface PromotionProviderMBean
{
	/** The module name, as in the ObjectName: {@code ebx-layout-designer}. */
	String getModule();

	/** The version of the contract this provider speaks: {@code 1.0.0}. */
	String getContractVersion();

	/**
	 * One request {@code {"method", "params"}} as JSON text; the answer {@code {"result": …}} or
	 * {@code {"error": {"type", "message"}}} as JSON text. Never throws.
	 *
	 * @param pSession the caller's {@code com.orchestranetworks.service.Session} (typed Object: the EBX classes are loaded once,
	 *        by Tomcat's common class loader, so the caller's instance IS a Session here)
	 */
	String handle(Object pSession, String pRequest);
}
