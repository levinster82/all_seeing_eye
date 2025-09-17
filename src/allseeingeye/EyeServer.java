
package allseeingeye;

import java.util.ArrayList;
import java.util.Collection;
import org.bitcoinj.core.Address;
import org.bitcoinj.core.Transaction;
import java.util.concurrent.LinkedBlockingQueue;

public class EyeServer
{
    private Config config;
    private TopicLoader topic_loader;
    private StratumLink link;
    private InterestTracker i_tracker;
    private boolean debug=false;
    private int single_id_mode=-1;
    private LinkedBlockingQueue<TxNote> notify_queue;
    private MetricSender metric_sender;

    public static void main(String args[])
        throws Exception
    {
        Config conf = new Config(args[0]);
        new EyeServer(conf);
    }

    public EyeServer(Config conf)
        throws Exception
    {

        this.config = conf;
        config.require("eye_db_driver");
        config.require("eye_db_uri");
        config.require("eye_db_username");
        config.require("eye_db_password");
        
        if (conf.isSet("debug")) debug=conf.getBoolean("debug");

        DB.openConnectionPool(
            "eye_db",
            config.get("eye_db_driver"),
            config.get("eye_db_uri"),
            config.get("eye_db_username"),
            config.get("eye_db_password"),
            32,
            16);

        notify_queue = new LinkedBlockingQueue<>();

        metric_sender = new MetricSender(this);

        topic_loader = new TopicLoader(this);
        link = new StratumLink(this);
        i_tracker = new InterestTracker(this);
        
        topic_loader.start();
        Thread.sleep(1000);
        link.start();

        for(int i=0; i<16; i++)
        {
            new NotifyThread().start();
        }

        new ElectrumTracker(this).start();

        Thread.sleep(8L * 3600L * 1000L);
        System.exit(0);


    }

    public Config getConfig(){return config;}
    public TopicLoader getTopicLoader(){ return topic_loader;}

    public boolean getDebug(){return debug;}


    public Collection<String> getWatchAddresses()
    {
        return i_tracker.getWatchAddresses();

        /*ArrayList<String> lst = new ArrayList<String>();
        lst.add("1JERKFaCeVPWocwKp44zqeE2B61pV5kmyn");
        return lst;*/
    }

    /*public void noteTransaction(Transaction tx)
    {
        try
        {
            notify_queue.put(tx);
        }
        catch(java.lang.InterruptedException e)
        {
            throw new RuntimeException(e);
        }

    }*/
    public void noteTransaction(String tx_hash, String addr)
    {
      try
      {
        TxNote note = new TxNote();
        note.tx_hash = tx_hash;
        note.addr = addr;
        notify_queue.put(note);
      }
        catch(java.lang.InterruptedException e)
        {
            throw new RuntimeException(e);
        }
    }

    public class NotifyThread extends Thread
    {
        public NotifyThread()
        {
            setName("NotifyThread");
            setDaemon(true);
           
        }
        public void run()
        {
            while(true)
            {
                try
                {
                    TxNote note = notify_queue.take();
                    i_tracker.heyLookATransaction(note.tx_hash, note.addr);
                }
                catch(Throwable t)
                {
                    t.printStackTrace();
                }


            }
        }
    }

    public StratumLink getLink()
    {
        return link;
    }
    public InterestTracker getInterestTracker()
    {
        return i_tracker;
    }

    public int getSingleIdMode()
    {
        return single_id_mode;
    }
    public MetricSender getMetricSender()
    {
        return metric_sender;
    }


    public static class TxNote
    {
      public String tx_hash;
      public String addr;
    }
}
