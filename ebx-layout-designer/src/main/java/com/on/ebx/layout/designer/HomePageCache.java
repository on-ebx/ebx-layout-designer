package com.on.ebx.layout.designer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * What a home page read for one user, kept for a short time: a page is drawn by two requests at its first display and
 * again at each navigation back to it, and a block may scan tens of thousands of records. An entry is given back only
 * while its stamp is the one asked (the last modification of the table read) and it is younger than the maximum age:
 * a change in the table shows at once, a change of permissions or in a linked table within the maximum age.
 * <p>
 * When several requests ask for the same thing at the same time (the two requests that draw a page, fifty users opening
 * their home page at nine), one computes and the others wait for its answer ({@link #compute}): a table is not
 * validated or scanned fifty times at once. This holds with a maximum age of 0 too.
 * <p>
 * {@code -Debx.layoutDesigner.homePage.cacheSeconds} (60 by default, 0: nothing is kept), read at each call.
 */
final class HomePageCache
{
	static final String PROPERTY = "ebx.layoutDesigner.homePage.cacheSeconds";
	static final int MAX_ENTRIES = 4000;

	private static final ConcurrentHashMap<String, Entry> ENTRIES = new ConcurrentHashMap<String, Entry>();
	/** The computations under way, by key and stamp. */
	private static final ConcurrentHashMap<String, CompletableFuture<Object>> FLIGHTS = new ConcurrentHashMap<String, CompletableFuture<Object>>();
	/** How long a request waits for another one's answer before computing its own. */
	static final long WAIT_SECONDS = 120L;

	private static final class Entry
	{
		final long stamp;
		final long at;
		final Object value;

		Entry(final long pStamp, final long pAt, final Object pValue)
		{
			this.stamp = pStamp;
			this.at = pAt;
			this.value = pValue;
		}
	}

	private HomePageCache()
	{
	}

	/** The maximum age of an entry, in milliseconds; 0 when the property says 0, a negative number or no number. */
	static long maxAgeMillis()
	{
		return HomePageCache.maxAgeMillis(System.getProperty(HomePageCache.PROPERTY));
	}

	static long maxAgeMillis(final String pValue)
	{
		if (pValue == null || pValue.trim().isEmpty())
		{
			return 60_000L;
		}
		try
		{
			final long seconds = Long.parseLong(pValue.trim());
			return seconds <= 0 ? 0L : Math.min(seconds, 3600L) * 1000L;
		}
		catch (final NumberFormatException ex)
		{
			return 0L;
		}
	}

	/** The value kept under this key, or null: none, another stamp, too old, or a maximum age of 0. */
	static Object get(final String pKey, final long pStamp, final long pNow, final long pMaxAge)
	{
		if (pMaxAge <= 0 || pKey == null)
		{
			return null;
		}
		final Entry e = HomePageCache.ENTRIES.get(pKey);
		if (e == null)
		{
			return null;
		}
		if (e.stamp != pStamp || pNow - e.at >= pMaxAge || pNow < e.at)
		{
			HomePageCache.ENTRIES.remove(pKey, e);
			return null;
		}
		return e.value;
	}

	static void put(final String pKey, final long pStamp, final long pNow, final long pMaxAge, final Object pValue)
	{
		if (pMaxAge <= 0 || pKey == null || pValue == null)
		{
			return;
		}
		if (HomePageCache.ENTRIES.size() >= HomePageCache.MAX_ENTRIES)
		{
			HomePageCache.ENTRIES.entrySet().removeIf(x -> pNow - x.getValue().at >= pMaxAge);
			if (HomePageCache.ENTRIES.size() >= HomePageCache.MAX_ENTRIES)
			{
				HomePageCache.ENTRIES.clear();
			}
		}
		HomePageCache.ENTRIES.put(pKey, new Entry(pStamp, pNow, pValue));
	}

	/**
	 * The value kept under this key, else the loader's, computed by ONE of the callers that ask at the same time: the
	 * others wait for it. A loader that fails fails for those who waited too, and nothing is kept. The value is shared:
	 * callers copy it before changing it.
	 */
	static Object compute(final String pKey, final long pStamp, final long pNow, final long pMaxAge, final Supplier<Object> pLoader)
	{
		final Object kept = HomePageCache.get(pKey, pStamp, pNow, pMaxAge);
		if (kept != null)
		{
			return kept;
		}
		final String flight = pKey + '\u0001' + pStamp;
		final CompletableFuture<Object> mine = new CompletableFuture<Object>();
		final CompletableFuture<Object> other = HomePageCache.FLIGHTS.putIfAbsent(flight, mine);
		if (other != null)
		{
			try
			{
				return other.get(HomePageCache.WAIT_SECONDS, TimeUnit.SECONDS);
			}
			catch (final ExecutionException ex)
			{
				if (ex.getCause() instanceof RuntimeException)
				{
					throw (RuntimeException) ex.getCause();
				}
				throw new IllegalStateException(ex.getCause());
			}
			catch (final InterruptedException ex)
			{
				Thread.currentThread().interrupt();
				return pLoader.get();
			}
			catch (final TimeoutException ex)
			{
				return pLoader.get();
			}
		}
		try
		{
			final Object value = pLoader.get();
			HomePageCache.put(pKey, pStamp, pNow, pMaxAge, value);
			mine.complete(value);
			return value;
		}
		catch (final RuntimeException ex)
		{
			mine.completeExceptionally(ex);
			throw ex;
		}
		catch (final Error ex)
		{
			mine.completeExceptionally(ex);
			throw ex;
		}
		finally
		{
			HomePageCache.FLIGHTS.remove(flight, mine);
		}
	}

	static int flights()
	{
		return HomePageCache.FLIGHTS.size();
	}

	static int size()
	{
		return HomePageCache.ENTRIES.size();
	}

	static void clear()
	{
		HomePageCache.ENTRIES.clear();
	}
}
