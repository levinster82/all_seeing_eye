
package allseeingeye;


import java.util.Map;
import java.util.TreeMap;
import java.util.List;
import java.util.LinkedList;
import java.sql.ResultSet;
import java.sql.Connection;
import java.sql.PreparedStatement;

public class TopicLoader extends Thread
{
    private volatile Map<Integer,TopicEntry> last_map;
    private EyeServer eye;

    public TopicLoader(EyeServer eye)
    {
        this.eye = eye;
        last_map = new TreeMap<Integer, TopicEntry>();

        setName("TopicLoader");
        setDaemon(true);
    }

    public void run()
    {
        while(true)
        {
            try
            {
                runInternal();
            }
            catch(Throwable t)
            {
                t.printStackTrace();
            }
            finally
            {
                try{sleep(25000L);} catch(Throwable t){}
            }
        }
    }

    private void runInternal() throws Exception
    {
        
        Connection conn = null;
        try
        {
        
            conn = DB.openConnection("eye_db");
            String s = "select * from topicmap";

            if (eye.getSingleIdMode() >=0)
            {
                s= "select * from topicmap where id=" + eye.getSingleIdMode();
            }

            PreparedStatement ps = conn.prepareStatement(s);
            ResultSet r = ps.executeQuery();

            TreeMap<Integer, TopicEntry> map = new TreeMap<Integer, TopicEntry>();

            while(r.next())
            {
                TopicEntry e=new TopicEntry(r);
                if (e.isValid())
                {
                    map.put(e.getId(), e);
                }
            }

            r.close();
            ps.close();

            //eye.getMetricSender().sendMetric("topics-count",map.size()); 
            //eye.getMetricSender().sendMetric("last-block-time", eye.getLink().getSecondsSinceLastBlock());

            ElasticReport.report("allseeingeye-topicload", 1.0);

            if (last_map.size() != map.size())
            {
                System.out.println("Loaded " + map.size() + " topic entries.");
            }


            last_map = map;

        }
        finally
        {
            DB.safeClose(conn);
        }

    }

    public Map<Integer, TopicEntry> getLastMap(){return last_map;}

    
}
