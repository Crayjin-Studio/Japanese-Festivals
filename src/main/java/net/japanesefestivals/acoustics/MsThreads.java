// Small stand-ins for the parts of Media Systems that the engine expects around it.
package net.japanesefestivals.acoustics;

final class MsThreads {
    private MsThreads() {}
    static Thread startDaemon(String name, Runnable task) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }
}
