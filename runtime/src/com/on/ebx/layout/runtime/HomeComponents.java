package com.on.ebx.layout.runtime;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The home page blocks other modules registered (1.32.0). Register in {@code handleServiceRegistration} (called again when the
 * module is redeployed) and unregister when the module stops; registering a name again replaces the previous component.
 */
public final class HomeComponents
{
	private static final Map<String, HomeComponent> COMPONENTS = new ConcurrentHashMap<String, HomeComponent>();

	private HomeComponents()
	{
	}

	public static void register(final String pName, final HomeComponent pComponent)
	{
		if (pName == null || pName.trim().isEmpty() || pComponent == null)
		{
			throw new IllegalArgumentException("a name and a component are needed");
		}
		HomeComponents.COMPONENTS.put(pName.trim(), pComponent);
	}

	public static void unregister(final String pName)
	{
		if (pName != null)
		{
			HomeComponents.COMPONENTS.remove(pName.trim());
		}
	}

	public static HomeComponent get(final String pName)
	{
		return pName == null ? null : HomeComponents.COMPONENTS.get(pName.trim());
	}

	public static Map<String, HomeComponent> all()
	{
		return Collections.unmodifiableMap(new TreeMap<String, HomeComponent>(HomeComponents.COMPONENTS));
	}
}
