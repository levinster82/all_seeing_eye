package allseeingeye;

import org.bitcoinj.core.Transaction;
import org.bitcoinj.core.TransactionInput;
import org.bitcoinj.core.TransactionOutput;
import org.bitcoinj.core.TransactionOutPoint;
import org.bitcoinj.core.Address;
import org.bitcoinj.script.Script;
import org.bitcoinj.script.ScriptException;
import org.bitcoinj.core.NetworkParameters;
import java.util.concurrent.ConcurrentHashMap;

import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedList;
import java.util.Collection;
import java.util.ArrayList;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.PreparedStatement;

public class InterestTracker
{
    private EyeServer server;

    private ElectrumLoad e_loader;
    private HDLoad hd_load;

    private NotificationWeasel weasel;

    public static final int GAP=21;


    private volatile Map<String, List<TopicEntry> > address_to_topic;

    //Maps MPK/chain -> index
    private Map<String, Integer> mpk_chain_idx = new ConcurrentHashMap<String, Integer>(16,0.5f, 256);

    //Maps address -> MPK/chain/index
    private Map<String, String> address_chain_idx = new ConcurrentHashMap<String, String>(16, 0.5f, 256);



    public InterestTracker(EyeServer server)
    {
        this.server = server;

        e_loader = new ElectrumLoad();

        hd_load = new HDLoad();

        weasel = new NotificationWeasel(server);

        address_to_topic = new HashMap<String, List<TopicEntry> >();

        loadMpkChainIdx();
    }

    private void loadMpkChainIdx()
    {
        Connection conn=null;
        try
        {
            conn = DB.openConnection("eye_db");
            PreparedStatement ps = conn.prepareStatement("Select * from mpk_chain_idx");

            ResultSet r = ps.executeQuery();
            while(r.next())
            {
                String key = r.getString("mpk") + "/" + r.getInt("chain");
                int idx = r.getInt("idx");
                mpk_chain_idx.put(key, idx);

            }

            r.close();
            ps.close();


        }
        catch(Throwable t)
        {
            t.printStackTrace();
        }
        finally
        {
            DB.safeClose(conn);
        }

    }

    private void updateMpkChainIdx(String mpk, int chain, int idx)
    {
        Connection conn=null;
        try
        {
            conn = DB.openConnection("eye_db");

            try
            {
                PreparedStatement ps = conn.prepareStatement("insert into mpk_chain_idx (mpk,chain,idx) values (?,?,?)");
                ps.setString(1, mpk);
                ps.setInt(2, chain);
                ps.setInt(3, idx);
                ps.execute();
                ps.close();
            }
            catch(java.sql.SQLIntegrityConstraintViolationException e){}

            {
                PreparedStatement ps = conn.prepareStatement("update mpk_chain_idx set idx=? where mpk=? and chain=?");
                ps.setInt(1, idx);
                ps.setString(2, mpk);
                ps.setInt(3, chain);
                ps.execute();
                ps.close();
 
            }

        }
        catch(Throwable t)
        {
            t.printStackTrace();
        }
        finally
        {
            DB.safeClose(conn);
        }


    }

    public synchronized Collection<String> getWatchAddresses()
    {
        Map<Integer, TopicEntry> topic_map = server.getTopicLoader().getLastMap();
        HashSet<String> addr_lst = new HashSet<String>();

        Map<String, List<TopicEntry> > addr_map = new HashMap<String, List<TopicEntry> >();

        for(TopicEntry e : topic_map.values())
        {
            if (e.isBitcoinAddress(e.getAddress()))
            {
                if (!addr_map.containsKey(e.getAddress()))
                {
                    addr_map.put(e.getAddress(), new LinkedList<TopicEntry>());
                }
            
                addr_map.get(e.getAddress()).add(e);
                addr_lst.add(e.getAddress());
            }
            else
            {
                for(int chain=0; chain<2; chain++)
                {
                    int end = GAP;
                    String key = e.getAddress() + "/" + chain;
                    {
                        if (mpk_chain_idx.containsKey(key))
                        {
                            end = mpk_chain_idx.get(key);
                        }
                    }

                    ArrayList<String> e_lst=new ArrayList<String>();

                    if (TopicEntry.isMasterPublicKey(e.getAddress()))
                    {
                        e_lst = e_loader.loadAddresses(e.getAddress(), chain, end);
                    }
                    if (TopicEntry.isHDPublicKey(e.getAddress()))
                    {
                        e_lst = hd_load.loadAddresses(e.getAddress(), chain, end);
                    }       
                    //System.out.println(e.getAddress() +"/" + chain + " end " + end + " = " + e_lst.size());

                    for(int i=0; i<e_lst.size(); i++)
                    {
                        address_chain_idx.put(e_lst.get(i), e.getAddress() +"/" + chain + "/" + i);
                    }

                    for(String addr : e_lst)
                    {
                        if (!addr_map.containsKey(addr))
                        {
                            addr_map.put(addr, new LinkedList<TopicEntry>());
                        }
            
                        addr_map.get(addr).add(e);
                        addr_lst.add(addr);

                    }
                    
                }
            }
        }

        address_to_topic = addr_map;

        return addr_lst;


    }

    /*public void heyLookATransaction(Transaction tx)
    {
        Collection<String> lst = getAllAddresses(tx);

        for(String s : lst)
        {
          heyLookATransaction(tx.getHash().toString(), s);
        }

    }*/

    public void heyLookATransaction(String tx_hash, String s)
    {

        {
            List<TopicEntry> topics = address_to_topic.get(s);
            if (topics != null)
            {
                for(TopicEntry e : topics)
                {
                    weasel.notify(e, tx_hash);
                }
            }
            
            if (address_chain_idx.containsKey(s))
            {
                String params = address_chain_idx.get(s);
                String[] split = params.split("/");
                String key = split[0] + "/" + split[1];
                int idx = Integer.parseInt(split[2]);

                int new_max = idx + GAP;
                {
                    if (!mpk_chain_idx.containsKey(key))
                    {
                        mpk_chain_idx.put(key, new_max);
                    }
                    else
                    {
                        int prev=mpk_chain_idx.get(key);
                        int lim = Math.max(mpk_chain_idx.get(key), new_max);
                        if (lim!=prev)
                        {
                            System.out.println("chain: " + key + " " + lim);
                        
                            mpk_chain_idx.put(key, lim);

                            updateMpkChainIdx(split[0], Integer.parseInt(split[1]), lim);
                        }
                    }
                }

            }
        }

    }
    
    public boolean isAddressInEntry(String addr, TopicEntry te)
    {
        if (addr == null) return false;
        List<TopicEntry> lst =  address_to_topic.get(addr);
        if (lst==null) return false;
        for(TopicEntry e : lst)
        {
            if (e.toString().equals(te.toString())) return true;
        }
        return false;
        
    }

    public Address getAddressForInput(TransactionInput in)
    {
        if (in.isCoinBase()) return null;

                try 
                {
                    Address a = in.getFromAddress();
                    return a;
                }
                catch(ScriptException e)
                {
                    //Lets try this the other way

                    try
                    {

                        TransactionOutPoint out_p = in.getOutpoint();
                        Transaction src_tx = server.getLink().getTransaction(out_p.getHash().toString());
                        TransactionOutput out = src_tx.getOutput((int)out_p.getIndex());
                        Address a = getAddressForOutput(out);
                        return a;
                    }
                    catch(ScriptException e2)
                    {
                        if (server.getDebug()) e2.printStackTrace();
                        return null;

                    }
                    catch(org.json.JSONException e2)
                    {
                        throw new RuntimeException(e2);
                    }
                }

    }
    public static Address getAddressForOutput(TransactionOutput out)
    {
            try
            {  
                Script script = out.getScriptPubKey();
                if (script.isSentToRawPubKey())
                {  
                    byte[] key = out.getScriptPubKey().getPubKey();
                    byte[] address_bytes = org.bitcoinj.core.Utils.sha256hash160(key);
                    Address a = new Address(NetworkParameters.prodNet(), address_bytes);
                    return a;
                }
                else
                {  
                    Address a = script.getToAddress(NetworkParameters.prodNet());
                    return a;
                }
            }
            catch(ScriptException e)
            {

            }
            return null;

    }


    public Collection<String> getAllAddresses(Transaction tx)
    {
        HashSet<String> lst = new HashSet<String>();

        for(TransactionInput in : tx.getInputs())
        {
            Address a = getAddressForInput(in);
            if (a!=null) lst.add(a.toString());
        }
        
        for(TransactionOutput out : tx.getOutputs())
        {
            try
            {
                Address a = getAddressForOutput(out);
                if (a != null)
                {
                    lst.add(a.toString());
                }
            }
            catch(ScriptException e)
            {
                if (server.getDebug()) e.printStackTrace();
            }
        }
        if (server.getDebug())
        {
            System.out.println(tx.getHash().toString() + " -> " + lst);
        }

        return lst;

    }

}
