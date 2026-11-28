package ar.edu.unc.fcefyn.pcp.tpfinal.monitor;

import java.util.concurrent.Semaphore;

public class Mutex {
    private final Semaphore semaforo;

    public Mutex() {
        this.semaforo = new Semaphore(1,true);
    }

    public boolean adquirir(){
        try {
            semaforo.acquire();
            return true;
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public void adquirirParaLimpieza() {
        semaforo.acquireUninterruptibly();
    }

    public void liberar(){
        semaforo.release();
    }

}
