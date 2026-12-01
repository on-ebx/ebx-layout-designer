package com.on.ebx.layout.designer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.ForkJoinWorkerThread;

/**
 * The threads that read the blocks of home pages at the same time. A pool of its own, smaller than the server: home
 * pages opened by many users at once use these threads and no more, and never make the explorer's requests wait on its
 * pool.
 * <p>
 * {@code -Debx.layoutDesigner.homePage.threads}: the number of threads, read once at first use. By default half the
 * processors, between 2 and 4. 1: the blocks are read one after the other by the request itself.
 */
final class HomePagePool
{
	static final String PROPERTY = "ebx.layoutDesigner.homePage.threads";

	private static ForkJoinPool pool;
	private static boolean stopped;

	private HomePagePool()
	{
	}

	/** The number of threads for this property value and this number of processors. */
	static int size(final String pValue, final int pProcessors)
	{
		final int byDefault = Math.max(2, Math.min(4, pProcessors / 2));
		if (pValue == null || pValue.trim().isEmpty())
		{
			return byDefault;
		}
		try
		{
			final int n = Integer.parseInt(pValue.trim());
			return n < 1 ? byDefault : Math.min(n, 32);
		}
		catch (final NumberFormatException ex)
		{
			return byDefault;
		}
	}

	private static synchronized ForkJoinPool pool()
	{
		if (HomePagePool.stopped)
		{
			return null;
		}
		if (HomePagePool.pool == null)
		{
			final int n = HomePagePool.size(System.getProperty(HomePagePool.PROPERTY), Runtime.getRuntime().availableProcessors());
			if (n <= 1)
			{
				return null;
			}
			final ClassLoader loader = HomePagePool.class.getClassLoader();
			HomePagePool.pool = new ForkJoinPool(n, p -> {
				final ForkJoinWorkerThread t = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
				t.setName("layout-designer-homepage-" + t.getPoolIndex());
				t.setDaemon(true);
				t.setContextClassLoader(loader);
				return t;
			}, null, false);
		}
		return HomePagePool.pool;
	}

	/** Runs the tasks at the same time on the pool, results in the order of the list; one after the other without a pool. */
	static <T> List<T> all(final List<Callable<T>> pTasks)
	{
		final List<T> out = new ArrayList<T>();
		final ForkJoinPool p = pTasks.size() <= 1 ? null : HomePagePool.pool();
		if (p == null || p.isShutdown())
		{
			for (final Callable<T> c : pTasks)
			{
				out.add(HomePagePool.call(c));
			}
			return out;
		}
		final List<ForkJoinTask<T>> forks = new ArrayList<ForkJoinTask<T>>();
		for (final Callable<T> c : pTasks)
		{
			forks.add(ForkJoinTask.adapt(c));
		}
		if (Thread.currentThread() instanceof ForkJoinWorkerThread && ((ForkJoinWorkerThread) Thread.currentThread()).getPool() == p)
		{
			// a block that has parts of its own (counts): fork and join, the waiting thread runs queued tasks meanwhile
			ForkJoinTask.invokeAll(forks);
		}
		else
		{
			for (final ForkJoinTask<T> f : forks)
			{
				p.execute(f);
			}
		}
		for (final ForkJoinTask<T> f : forks)
		{
			out.add(f.join());
		}
		return out;
	}

	private static <T> T call(final Callable<T> pTask)
	{
		try
		{
			return pTask.call();
		}
		catch (final RuntimeException ex)
		{
			throw ex;
		}
		catch (final Exception ex)
		{
			throw new IllegalStateException(ex.getMessage(), ex);
		}
	}

	/** Stops the pool when the module is unloaded (its threads carry the webapp's class loader). Safe to call twice. */
	static synchronized void shutdown()
	{
		HomePagePool.stopped = true;
		if (HomePagePool.pool != null)
		{
			HomePagePool.pool.shutdownNow();
			HomePagePool.pool = null;
		}
	}

	/** The pool's thread count, 0 when none was started (for the tests). */
	static synchronized int threads()
	{
		return HomePagePool.pool == null ? 0 : HomePagePool.pool.getParallelism();
	}
}
