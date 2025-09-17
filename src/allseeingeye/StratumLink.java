package allseeingeye;

import java.net.Socket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.SocketFactory;
import java.util.Collection;
import java.util.Scanner;
import java.util.HashMap;
import java.util.HashSet;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.io.PrintStream;

import org.json.JSONObject;
import org.json.JSONArray;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.commons.codec.binary.Hex;
import org.bitcoinj.core.Transaction;
import org.bitcoinj.core.NetworkParameters;


public class StratumLink extends Thread
{
    private EyeServer eye;
    private AtomicLong next_job_id = new AtomicLong(0);

    private volatile boolean terminated;

    private LinkedBlockingQueue<JSONObject> out_queue;

    private HashMap<String, String> request_to_address_map;

    private HashMap<String, String> last_known_tx_hash;
    private HashSet<String> requested_addrs;

    private LinkedBlockingQueue<String> in_queue;

    private LRUCache<String, BasicFuture<Transaction> > tx_waiters;
    private LRUCache<String, Boolean> requested_tx;
    private long last_new_block = System.currentTimeMillis();

    private HashMap<String, String> script_hash_to_addr_map = new HashMap<>();


    public StratumLink(EyeServer eye)
    {
        this.eye = eye;
        Config conf = eye.getConfig();

        last_known_tx_hash=new HashMap<String,String>(1024,0.5f);


        conf.require("electrum_host");
        conf.require("electrum_port");

        in_queue = new LinkedBlockingQueue<String>();

        tx_waiters = new LRUCache<String, BasicFuture<Transaction> >(4096);
        requested_tx = new LRUCache<String, Boolean>(8192);

        setDaemon(true);
        setName("StratumLink");

    }

    private String getNextJobId()
    {
        return "" + next_job_id.getAndIncrement();
    }

    public void run()
    {
        
        for(int i=0; i<16; i++)
        {
            new InProcThread().start();
        }
        new KeepAliveThread().start();
        while(true)
        {
            try
            {
                Thread.sleep(1000);
                runConnection();
            }
            catch(Throwable t)
            {
                t.printStackTrace();
            }

        }
    }


    private void runConnection()
        throws Exception
    {
        System.out.println("Starting connection");
        Config conf = eye.getConfig();
        requested_addrs = new HashSet<String>();
        out_queue =  new LinkedBlockingQueue<JSONObject>();
        in_queue.clear();

        terminated=false;

        request_to_address_map = new HashMap<String, String>(2048, 0.5f);
        //request_to_hash_tx_map = new HashMap<String, String>(2048, 0.5f);

        int conns=conf.getInt("electrum_connections");
        SocketFactory sock_factory = new TrustEraser().getFactory();  //SSLSocketFactory.getDefault();

        for(int i=0; i<conns; i++)
        {
            System.out.println("NEW SERVER CONNECTION");
            SSLSocket sock = (SSLSocket)sock_factory.createSocket(conf.get("electrum_host"), conf.getInt("electrum_port"));

            sock.startHandshake();
            //Socket sock = new Socket(conf.get("electrum_host"), conf.getInt("electrum_port"));
            
            new InThread(sock).start();
            new OutThread(sock).start();

        }
        subscribeBlocks();

            
        while(!terminated)
        {
            refreshAddresses();
            Thread.sleep(10000); 
        }

        System.out.println("Connection lost");


    }

    private void refreshAddresses()
    {
        try
        {
            Collection<String> lst = eye.getWatchAddresses();
            if (eye.getDebug()) System.out.println("There are " + lst.size() + " watch addresses");

            for(String s : lst)
            {
                if (!requested_addrs.contains(s))
                {
                    subscribe(s);
                    requested_addrs.add(s);
                }
            }
            if (eye.getDebug()) System.out.println("Out queue depth: " + out_queue.size());

            ElasticReport.report("allseeingeye-watcher", 1.0);
        }
        catch(Exception e)
        {
            e.printStackTrace();    
        }
 
    }

    private void subscribeBlocks()
        throws Exception
    {
        String id = getNextJobId();
        JSONObject obj = new JSONObject();
        obj.put("id", "blocks");
        obj.put("jsonrpc", "2.0");
        obj.put("method","blockchain.headers.subscribe");
        JSONArray arr = new JSONArray();
        obj.put("params", arr);

        sendMessage(obj);
 

    }

    private void subscribe(String s)
        throws Exception
    {
        String id = getNextJobId();
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("method","blockchain.scripthash.subscribe");
        obj.put("jsonrpc", "2.0");


        JSONArray arr = new JSONArray();
        NetworkParameters params = NetworkParameters.prodNet();
        String script_hash = AddrUtil.getScriptHashForAddressString(params, s);
        synchronized(script_hash_to_addr_map)
        {
          script_hash_to_addr_map.put(script_hash, s);
        }

        arr.put(script_hash);
        obj.put("params", arr);

        synchronized(request_to_address_map)
        {
            request_to_address_map.put(id, s);
        }

        sendMessage(obj);
 
    }

    public void sendMessage(JSONObject msg)
    {
        try
        {
            out_queue.put(msg);
        }
        catch(java.lang.InterruptedException e)
        {
            throw new RuntimeException(e);
        }
    }

    public class OutThread extends Thread
    {
        private Socket out_sock;
        public OutThread(Socket sock)
        {
            out_sock = sock;
            setName("OutThread");
            setDaemon(true);
        }

        public void run()
        {
            try
            {
                PrintStream out = new PrintStream(out_sock.getOutputStream());
                while(!terminated)
                {
                    //Using poll rather than take so this thread will
                    //exit if the connection is closed.  Otherwise,
                    //it would wait forever on this queue
                    JSONObject msg = out_queue.poll(5, TimeUnit.SECONDS);
                    if (msg != null)
                    {

                        String msg_str = msg.toString();
                        out.println(msg_str);
                        out.flush();

                        if (eye.getDebug()) System.out.println("Out: " + msg.toString());
                    }

                }

            }
            catch(Exception e)
            {
                e.printStackTrace();
            }
            finally
            {
                try
                {
                    out_sock.close();
                }
                catch(Throwable t){}
                terminated=true;
            }

        }
    }

    public class InThread extends Thread
    {
        private Socket sock;
        public InThread(Socket sock)
        {
            this.sock = sock;
            setName("InThread");
            setDaemon(true);
        }

        public void run()
        {
            try
            {
                Scanner scan = new Scanner(sock.getInputStream());

                while(!terminated)
                {
                    String line = scan.nextLine();
                    line = line.trim();
                    if (line.length() > 0)
                    {
                        in_queue.put(line);
                    }
                    if (eye.getDebug())
                    {
                        System.out.println("In: " + line);
                    }

                }

            }
            catch(Exception e)
            {
                e.printStackTrace();
            }
            finally
            {
                try
                {
                    sock.close();
                }
                catch(Exception e){}
                terminated=true;
            }

        }
    }
    public class InProcThread extends Thread
    {
        public InProcThread()
        {
            setName("InProcThread");
            setDaemon(true);
        }

        public void run()
        {
            while(true)
            {
                try
                {
                    String line = in_queue.take();
                    JSONObject msg = new JSONObject(line);
                    processInMessage(msg);
                    
   
                }
                catch(Throwable t)
                {
                    t.printStackTrace();
                }

            }

        }
    }

    private void processInMessage(JSONObject msg)
        throws Exception
    {
        if (msg.isNull("id"))
        {
            if (msg.has("method"))
            {
                if (msg.getString("method").equals("blockchain.scripthash.subscribe"))
                {
                  System.out.println("shs: " + msg);
                    JSONArray arr = msg.getJSONArray("params");
                    String scripthash = arr.getString(0);
                    String hash = arr.getString(1);
                    String addr = null;
                    synchronized(script_hash_to_addr_map)
                    {
                      addr = script_hash_to_addr_map.get(scripthash);
                    }

                    noteAddressHash(addr, scripthash,hash);

                }
                if (msg.getString("method").equals("blockchain.headers.subscribe"))
                {
                    last_new_block = System.currentTimeMillis(); 
                }
            }

        }
        else if (msg.has("id"))
        {
            String id = msg.getString("id");
            if (id.equals("blocks")) return;
           
            String addr = null;
            synchronized(request_to_address_map)
            {
                addr = request_to_address_map.get(id);
            }
            if (addr != null)
            {
                if (!msg.has("result"))
                {
                    System.out.println("Why does this have no result: " + msg);
                }

                Object res = msg.get("result");
                if (res instanceof String)
                {
                    String hash = msg.getString("result");

                    NetworkParameters params = NetworkParameters.prodNet();
                    String script_hash = AddrUtil.getScriptHashForAddressString(params, addr);
                    noteAddressHash(addr, script_hash, hash);
                }
                else if (res instanceof JSONArray)
                {
                    JSONArray lst = msg.getJSONArray("result");
                    for(int i=0; i<lst.length(); i++)
                    {
                        JSONObject o = lst.getJSONObject(i);
                        String tx_hash = o.getString("tx_hash");
                        int height = o.getInt("height");
                        noteTransaction(addr, tx_hash, height);

                    }

                }
            }
            else
            {
                //String tx_hash = request_to_hash_tx_map.get(id);
                if (!msg.isNull("result"))
                {

                    try
                    {
                        String tx_data = msg.getString("result");
                        noteTransactionData(tx_data);
                    }
                    catch(org.json.JSONException e)
                    {
                        System.out.println(msg);
                        throw e;
                    }
                }
            }

        }

    }

    private void noteAddressHash(String addr, String scripthash, String hash)
        throws org.json.JSONException
    {
        System.out.print("#");
        if (eye.getDebug()) System.out.println("Address hash: " + addr + " -> " + hash);
        if (hash.equals("af7fc1793e78d7d431a468f562838ffe")) return;

        if (last_known_tx_hash.containsKey(addr))
        {
            if (last_known_tx_hash.get(addr).equals(hash)) return;
        }

            String id = getNextJobId();
            JSONObject obj = new JSONObject();
            obj.put("id", id);
            obj.put("jsonrpc", "2.0");
            obj.put("method","blockchain.scripthash.get_history");

            JSONArray arr = new JSONArray();
            arr.put(scripthash);
            obj.put("params", arr);

            synchronized(request_to_address_map)
            {
                request_to_address_map.put(id, addr);
            }

            sendMessage(obj);

        last_known_tx_hash.put(addr,hash);
    }
    private void noteTransaction(String addr, String tx_hash, int height)
        throws org.json.JSONException
    {
        if (eye.getDebug()) System.out.println("Transaction " + addr + " -> " + tx_hash);

        eye.noteTransaction(tx_hash, addr);

        /*String id = getNextJobId();
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("jsonrpc", "2.0");
        obj.put("method","blockchain.transaction.get");
        JSONArray arr = new JSONArray();
        arr.put(tx_hash);
        arr.put(height);
        obj.put("params", arr);

        synchronized(requested_tx)
        {
            if (requested_tx.containsKey(tx_hash)) return;
        }

        //request_to_hash_tx_map.put(id, tx_hash);

        sendMessage(obj);
        synchronized(requested_tx)
        {
            requested_tx.put(tx_hash, true);
        }*/

    }

    public Transaction getTransaction(String tx_hash)
        throws org.json.JSONException
    {
        String id = getNextJobId();
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("jsonrpc", "2.0");
        obj.put("method","blockchain.transaction.get");

        JSONArray arr = new JSONArray();
        arr.put(tx_hash);
        obj.put("params", arr);

        BasicFuture<Transaction> f;

        synchronized(tx_waiters)
        {
            f = tx_waiters.get(tx_hash);
            if (f == null)
            {
                f = new BasicFuture<Transaction>();
                tx_waiters.put(tx_hash, f);
            }
        }
        if (!f.isDone())
        {
            sendMessage(obj);

            synchronized(requested_tx)
            {
                requested_tx.put(tx_hash, true);
            }
        }

        try
        {
            return f.get();
        }
        catch(java.lang.InterruptedException e)
        {
            throw new RuntimeException(e);
        }

       
    }


    private void noteTransactionData(String tx_data)
        throws Exception
    {
        byte[] data = Hex.decodeHex(tx_data.toCharArray());

        NetworkParameters params = NetworkParameters.prodNet();
        try
        {
            Transaction tx = new Transaction(params, data);
            if (tx.getHash().toString().equals("eba2a7663ba261b044bea777cb7afc6be0b334f0eae3cf6d9de39c0c3ef13393"))
            {
                System.out.print("k");
            }
            else
            {
                System.out.print(".");
            
            
                if (eye.getDebug()) System.out.println("Got TX: "  +tx.getHash());
                synchronized(tx_waiters)
                {
                    BasicFuture<Transaction> f = tx_waiters.get(tx.getHash().toString());
                    if (f != null) f.complete(tx);
                }
                //eye.noteTransaction(tx);
            }

        }
        catch(org.bitcoinj.core.ProtocolException e)
        {
            System.out.println("Unable to decode transaction");
        }

        //System.out.println(tx.toString());

    }

    public class KeepAliveThread extends Thread
    {
        public void KeepAliveThread()
        {
            setName("KeepAliveThread");
            setDaemon(true);
        }

        public void run()
        {

            Config conf = eye.getConfig();
            int conns=conf.getInt("electrum_connections");
            while(true)
            {
                try
                {
                    Thread.sleep(120000);
                    for(int i=0; i<conns; i++)
                    {
                        String id = getNextJobId();
                        JSONObject obj = new JSONObject();
                        obj.put("id", id);
                        obj.put("jsonrpc", "2.0");
                        obj.put("method","blockchain.transaction.get");

                        JSONArray arr = new JSONArray();
                        arr.put("eba2a7663ba261b044bea777cb7afc6be0b334f0eae3cf6d9de39c0c3ef13393");
                        obj.put("params", arr);
                    
                    
                        sendMessage(obj);
                    }


                }
                catch(Throwable t)
                {
                    t.printStackTrace();
                }
            }


        }


    }

    public double getSecondsSinceLastBlock()
    {
        double sec = (System.currentTimeMillis() - last_new_block) / 1000.0;
        return sec;
    }

}
