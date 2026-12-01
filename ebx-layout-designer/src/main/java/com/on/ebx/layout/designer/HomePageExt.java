package com.on.ebx.layout.designer;

import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.on.ebx.layout.runtime.HomeComponent;
import com.on.ebx.layout.runtime.HomeComponents;
import com.on.ebx.layout.runtime.LayoutStore;
import com.orchestranetworks.service.Session;

/**
 * Home page blocks of other modules (1.32.0): a block of type {@code ext:<name>} is drawn by the {@link HomeComponent} a module
 * registered under that name, in the reader's session, its answer kept per reader for the time the component says.
 */
final class HomePageExt
{
	static final String PREFIX = "ext:";

	private HomePageExt()
	{
	}

	static boolean is(final String pType)
	{
		return pType != null && pType.startsWith(HomePageExt.PREFIX) && pType.length() > HomePageExt.PREFIX.length();
	}

	static String name(final String pType)
	{
		return HomePageExt.is(pType) ? pType.substring(HomePageExt.PREFIX.length()).trim() : "";
	}

	/** {html} drawn by the component, or {missing: true} when no module offers it now. */
	static ObjectNode read(final Session pSession, final JsonNode pBlock, final String pType, final Locale pLocale)
	{
		final String name = HomePageExt.name(pType);
		final HomeComponent component = HomeComponents.get(name);
		if (component == null)
		{
			return LayoutStore.json().createObjectNode().put("missing", true).put("name", name);
		}
		final long keep;
		try
		{
			keep = Math.max(0, Math.min(3600, component.cacheSeconds())) * 1000L;
		}
		catch (final LinkageError ex)
		{
			// the module that registered it was stopped without unregistering it
			return LayoutStore.json().createObjectNode().put("missing", true).put("name", name);
		}
		if (keep == 0L)
		{
			return HomePageExt.draw(component, pSession, pBlock, pLocale);
		}
		final String key = HomePageData.key(pSession, pLocale, pType, pBlock);
		return ((ObjectNode) HomePageCache.compute(key, 0L, System.currentTimeMillis(), keep,
			() -> HomePageExt.draw(component, pSession, pBlock, pLocale))).deepCopy();
	}

	private static ObjectNode draw(final HomeComponent pComponent, final Session pSession, final JsonNode pBlock, final Locale pLocale)
	{
		final String html;
		try
		{
			html = pComponent.render(pSession, pBlock, pLocale);
		}
		catch (final LinkageError ex)
		{
			throw new IllegalStateException("the module of this block is not running: " + ex);
		}
		return LayoutStore.json().createObjectNode().put("html", html == null ? "" : html);
	}

	/** The builder's palette: [{n, l, d, spec}] of every registered component. */
	static ArrayNode palette(final Locale pLocale)
	{
		final ArrayNode out = LayoutStore.json().createArrayNode();
		for (final Map.Entry<String, HomeComponent> e : HomeComponents.all().entrySet())
		{
			try
			{
				final ObjectNode o = out.addObject();
				o.put("n", e.getKey());
				final String l = e.getValue().getLabel(pLocale);
				o.put("l", l == null || l.trim().isEmpty() ? e.getKey() : l.trim());
				final String d = e.getValue().getDescription(pLocale);
				if (d != null && !d.trim().isEmpty())
				{
					o.put("d", d.trim());
				}
				final String spec = e.getValue().designerSpec();
				if (spec != null && !spec.trim().isEmpty())
				{
					try
					{
						o.set("spec", LayoutStore.json().readTree(spec));
					}
					catch (final Exception ex)
					{
						o.put("specError", String.valueOf(ex.getMessage()));
					}
				}
			}
			catch (final RuntimeException | LinkageError ex)
			{
				// a component whose module is gone: left out of the palette
				out.remove(out.size() - 1);
			}
		}
		return out;
	}
}
