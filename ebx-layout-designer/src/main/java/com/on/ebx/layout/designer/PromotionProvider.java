package com.on.ebx.layout.designer;

import java.lang.management.ManagementFactory;

import javax.management.MBeanServer;
import javax.management.ObjectName;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Session;

/**
 * The Layout Designer as a provider of the promotion between environments (contract {@code ebx-promotion.provider} 1.0.0,
 * ebx-connectors {@code docs/PROMOTION.md}): the MBean {@value #OBJECT_NAME} of the platform MBean server, called by the
 * screens "Export for another environment" and "Import from another environment" of ebx-connectors. Operations
 * {@code describe}, {@code inventory}, {@code export}, {@code check}, {@code import} ({@link PromotionService}); kinds and keys
 * in {@link PromotionPlan}.
 * <p>
 * Registered at repository startup, unregistered when the module stops (a stale registration would pin a stopped class
 * loader). {@code -Debx.layoutDesigner.promotion=false}: not registered at all.
 */
public final class PromotionProvider implements PromotionProviderMBean
{
	public static final String OBJECT_NAME = "com.on.ebx.promotion:type=Provider,module=" + PromotionPlan.MODULE;
	/** JVM property: {@code false} keeps the provider unregistered (read at repository startup). */
	public static final String ENABLED_PROPERTY = "ebx.layoutDesigner.promotion";
	/** A request bigger than this is refused before it is parsed (a home page holds up to 1.9 million characters). */
	static final int MAX_REQUEST_CHARS = 256 * 1024 * 1024;
	static final String[] METHODS = { "describe", "inventory", "export", "check", "import" };

	private static final ObjectMapper JSON = new ObjectMapper();

	/** Runs one operation: the EBX service in production, a fake in the offline tests. */
	interface Dispatcher
	{
		JsonNode call(Session pSession, String pMethod, JsonNode pParams) throws PromotionPlan.Refusal;
	}

	static final Dispatcher SERVICE = new Dispatcher()
	{
		@Override
		public JsonNode call(final Session pSession, final String pMethod, final JsonNode pParams) throws PromotionPlan.Refusal
		{
			return new PromotionService(pSession, com.orchestranetworks.instance.Repository.getDefault()).call(pMethod, pParams);
		}
	};

	@Override
	public String getModule()
	{
		return PromotionPlan.MODULE;
	}

	@Override
	public String getContractVersion()
	{
		return PromotionPlan.CONTRACT;
	}

	@Override
	public String handle(final Object pSession, final String pRequest)
	{
		// the caller's thread carries the caller's context class loader: run this module's code with its own
		final Thread thread = Thread.currentThread();
		final ClassLoader previous = thread.getContextClassLoader();
		thread.setContextClassLoader(PromotionProvider.class.getClassLoader());
		try
		{
			return PromotionProvider.write(PromotionProvider.respond(pSession, pRequest, PromotionProvider.SERVICE));
		}
		catch (final RuntimeException | LinkageError ex)
		{
			return "{\"error\":{\"type\":\"INTERNAL\",\"message\":\"Internal error of the Layout Designer's promotion provider.\"}}";
		}
		finally
		{
			thread.setContextClassLoader(previous);
		}
	}

	/** True unless {@code -Debx.layoutDesigner.promotion=false}. */
	public static boolean enabled()
	{
		final String value = System.getProperty(PromotionProvider.ENABLED_PROPERTY);
		return value == null || !"false".equalsIgnoreCase(value.trim());
	}

	/** One request, answered {@code {"result"}} or {@code {"error": {"type", "message"}}}; never throws. */
	static ObjectNode respond(final Object pSession, final String pRequest, final Dispatcher pDispatcher)
	{
		String method = null;
		try
		{
			if (pRequest == null || pRequest.trim().isEmpty())
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "The request is empty: send {\"method\": \"…\", \"params\": {…}}.");
			}
			if (pRequest.length() > PromotionProvider.MAX_REQUEST_CHARS)
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "The request is too big (" + pRequest.length() / (1024 * 1024) + " MB): move fewer items at a time.");
			}
			final JsonNode request;
			try
			{
				request = PromotionProvider.JSON.readTree(pRequest);
			}
			catch (final Exception ex)
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "The request is not JSON: send {\"method\": \"…\", \"params\": {…}}.");
			}
			if (request == null || !request.isObject())
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "The request must be one JSON object {\"method\": \"…\", \"params\": {…}}.");
			}
			final JsonNode m = request.get("method");
			if (m == null || !m.isTextual() || m.asText().trim().isEmpty())
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "The request has no method: one of describe, inventory, export, check, import.");
			}
			method = m.asText().trim();
			if (!java.util.Arrays.asList(PromotionProvider.METHODS).contains(method))
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "Unknown method '" + method + "': one of describe, inventory, export, check, import.");
			}
			final JsonNode params = request.get("params");
			if (params != null && !params.isNull() && !params.isObject())
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "params must be an object.");
			}
			if (pSession == null)
			{
				throw new PromotionPlan.Refusal("FORBIDDEN", "No session: pass the caller's ON EBX Session as the first argument.");
			}
			if (!(pSession instanceof Session))
			{
				throw new PromotionPlan.Refusal("INVALID_REQUEST", "The first argument must be an ON EBX Session (com.orchestranetworks.service.Session).");
			}
			final ObjectNode out = PromotionProvider.JSON.createObjectNode();
			out.set("result", pDispatcher.call((Session) pSession, method, params == null || params.isNull() ? PromotionProvider.JSON.createObjectNode() : params));
			return out;
		}
		catch (final PromotionPlan.Refusal ex)
		{
			return PromotionProvider.error(ex.type, ex.getMessage());
		}
		catch (final RuntimeException ex)
		{
			// check writes and logs nothing; the other operations leave a line for the operator
			if (!"check".equals(method))
			{
				PromotionProvider.log(method, ex);
			}
			return PromotionProvider.error("INTERNAL", "Internal error during '" + method + "': " + PromotionProvider.firstLine(ex.getMessage())
				+ ". Try again; if it persists, look at the kernel log of the instance.");
		}
	}

	static ObjectNode error(final String pType, final String pMessage)
	{
		final ObjectNode out = PromotionProvider.JSON.createObjectNode();
		final ObjectNode error = out.putObject("error");
		error.put("type", pType);
		error.put("message", pMessage == null ? pType : pMessage);
		return out;
	}

	private static String firstLine(final String pText)
	{
		if (pText == null)
		{
			return "no message";
		}
		final int nl = pText.indexOf('\n');
		final String line = nl < 0 ? pText : pText.substring(0, nl);
		return line.length() > 300 ? line.substring(0, 300) + "…" : line;
	}

	private static void log(final String pMethod, final RuntimeException pFailure)
	{
		try
		{
			LoggingCategory.getKernel().error("[layout-designer] promotion '" + pMethod + "' failed: " + pFailure);
		}
		catch (final RuntimeException | LinkageError ex)
		{
			// offline: the answer carries the failure
		}
	}

	private static String write(final JsonNode pAnswer)
	{
		try
		{
			return PromotionProvider.JSON.writeValueAsString(pAnswer);
		}
		catch (final Exception ex)
		{
			return "{\"error\":{\"type\":\"INTERNAL\",\"message\":\"The answer could not be written as JSON.\"}}";
		}
	}

	/** Registers the provider, replacing a stale registration left by a previous load of this module. */
	public static void register()
	{
		try
		{
			final MBeanServer server = ManagementFactory.getPlatformMBeanServer();
			final ObjectName name = new ObjectName(PromotionProvider.OBJECT_NAME);
			if (server.isRegistered(name))
			{
				server.unregisterMBean(name);
			}
			server.registerMBean(new PromotionProvider(), name);
		}
		catch (final Exception ex)
		{
			throw new IllegalStateException("Could not register the promotion provider " + PromotionProvider.OBJECT_NAME, ex);
		}
	}

	/** Unregisters the provider; never throws. */
	public static void unregister()
	{
		try
		{
			final MBeanServer server = ManagementFactory.getPlatformMBeanServer();
			final ObjectName name = new ObjectName(PromotionProvider.OBJECT_NAME);
			if (server.isRegistered(name))
			{
				server.unregisterMBean(name);
			}
		}
		catch (final Exception ex)
		{
			// shutting down: nothing to do
		}
	}
}
