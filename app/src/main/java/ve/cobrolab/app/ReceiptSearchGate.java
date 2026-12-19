package ve.cobrolab.app;

/** A single search request, scoped to the current receipt and consumed in the foreground. */
final class ReceiptSearchGate {
    private int queued=-1;
    void queue(int sequence){queued=sequence;}
    void cancel(){queued=-1;}
    boolean queued(){return queued>=0;}
    boolean consume(int sequence,int step,boolean foreground,boolean busy,boolean blocked,boolean hasMessage){
        if(queued<0)return false;
        if(queued!=sequence||step!=3||blocked||hasMessage){cancel();return false;}
        if(!foreground||busy)return false;
        cancel();return true;
    }
}
