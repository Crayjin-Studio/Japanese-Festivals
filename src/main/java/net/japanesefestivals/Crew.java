package net.japanesefestivals;

import com.mojang.logging.LogUtils;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Shares the shells of one frame between a few threads. Light only adds up, so the order in which they are drawn does not matter. */
final class Crew {
    private Crew() {}
    /** Helpers beside the render thread. */
    private static final int HELPERS=Math.clamp(Runtime.getRuntime().availableProcessors()-2,0,3);
    private static final Brush[] BRUSHES=new Brush[HELPERS];
    private static ExecutorService pool;

    static void paint(List<Sky.Bloom> shells,float partial,int burning) {
        var seen=new ArrayList<Sky.Bloom>(shells.size());
        for(var s:shells) if(Sky.ticks+partial>=s.start && s.seen()) seen.add(s);
        // Waking the others for a single flower would take longer than painting it.
        int helpers=burning<120?0:Math.min(HELPERS,seen.size()-1);
        var next=new AtomicInteger();
        var others=new ArrayList<Future<?>>(3);
        for(int i=0;i<helpers;i++) {
            if(BRUSHES[i]==null) BRUSHES[i]=new Brush();
            var brush=BRUSHES[i];
            others.add(pool().submit(()->work(seen,next,brush,partial)));
        }
        work(seen,next,Sky.brush,partial);
        for(var o:others) try { o.get(); }
        catch(ExecutionException e) { LogUtils.getLogger().error("Japanese Festivals: a shell could not be painted",e.getCause()); }
        catch(InterruptedException e) { Thread.currentThread().interrupt(); }
        for(int i=0;i<helpers;i++) BRUSHES[i].flush();
    }
    private static void work(List<Sky.Bloom> shells,AtomicInteger next,Brush brush,float partial) {
        for(int i;(i=next.getAndIncrement())<shells.size();) shells.get(i).render(brush,(Sky.ticks-shells.get(i).start+partial)/20.);
    }
    private static ExecutorService pool() {
        if(pool==null) pool=Executors.newFixedThreadPool(HELPERS,r->{
            var t=new Thread(r,"Fireworks");
            t.setDaemon(true);
            return t;
        });
        return pool;
    }
}
