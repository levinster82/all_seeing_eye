package allseeingeye;

import org.bitcoinj.core.Transaction;

import java.sql.PreparedStatement;
import java.sql.Connection;
import java.sql.ResultSet;

import com.amazonaws.services.sns.AmazonSNSClient;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.services.sns.model.PublishRequest;

import org.bitcoinj.core.TransactionInput;
import org.bitcoinj.core.TransactionOutput;
import org.bitcoinj.core.TransactionOutPoint;
import org.bitcoinj.core.Address;
import org.bitcoinj.core.NetworkParameters;
import org.bitcoinj.script.ScriptException;

import java.text.DecimalFormat;

import java.util.HashSet;
import java.util.Scanner;

import java.math.BigInteger;

public class NotificationWeasel
{
    private EyeServer server;
    private AmazonSNSClient sns;

    private HashSet<String> delivered_set=new HashSet<String>(16,0.5f);


    public NotificationWeasel(EyeServer server)
    {
        this.server = server;
        Config conf = server.getConfig();

        BasicAWSCredentials creds = new BasicAWSCredentials(conf.get("aws_sns_key"), conf.get("aws_sns_secret"));

        sns = new AmazonSNSClient(creds);
        sns.setEndpoint("sns.us-west-2.amazonaws.com");
    }

    public void notify(TopicEntry e, String tx_hash)
    {
        Connection conn = null;
        try
        {
            conn = DB.openConnection("eye_db");

            PreparedStatement ps = conn.prepareStatement("select * from tx_notify where topicmap_id=? and tx=?");
            ps.setInt(1, e.getId());
            ps.setString(2, tx_hash);
            ResultSet r = ps.executeQuery();
            if (!r.next())
            {
                Transaction tx = server.getLink().getTransaction(tx_hash);
                doNotification(conn, e, tx);
            }
            r.close();
            ps.close();

            

        }
        catch(java.sql.SQLException x)
        {
            x.printStackTrace();
        }
        catch(org.json.JSONException x)
        {
            x.printStackTrace();
        }
        finally
        {
            DB.safeClose(conn);
        }
        
    }

    public String doDirectPublish(String topic, String subject, String body)
    {
      System.out.println("Publish: " + topic + " sub: " + subject + " body: " + body.length());
      try
      {
        return sns.publish(new PublishRequest(topic, body, subject)).getMessageId(); 
      }
      catch(Exception e)
      {
        e.printStackTrace();
        return "error";
      }
    }

    private synchronized void doNotification(Connection conn, TopicEntry e, Transaction tx)
        throws java.sql.SQLException
    {
        String key = e.toString() + "/" + tx.getHash().toString();

        if (delivered_set.contains(key)) return;

        double fund_change = getBitcoinIOReport(e,tx);


        String publish_id = null;
        if (Math.abs(fund_change) >= e.getMinCare())
        {
            System.out.println(prettyPrintTx(e, tx, fund_change));
            String msg = prettyPrintTx(e,tx, fund_change);
            Scanner scan = new Scanner(msg);
            String subject = scan.nextLine();

            publish_id = sns.publish(new PublishRequest(
                e.getTopic(), 
                msg, 
                subject
                )).getMessageId();
        }
        else
        {
            return;
            //publish_id="nocare";
        }


        PreparedStatement ps = conn.prepareStatement("insert into tx_notify (topicmap_id, tx, publish_id) values (?,?,?)");
        ps.setInt(1,e.getId());
        ps.setString(2, tx.getHash().toString());
        ps.setString(3, publish_id);
        ps.execute();
        ps.close();

        delivered_set.add(key);

    }

    public String prettyPrintTx(TopicEntry e, Transaction tx, double fund_change)
    {
        StringBuilder sb=new StringBuilder();

        DecimalFormat df = new DecimalFormat("0.00000000");
        String bal_change = df.format(fund_change);


        sb.append(e.getSubject());
        sb.append(" (");
        sb.append(bal_change);
        sb.append(") ");
        sb.append(tx.getHashAsString());
        sb.append("\n");
        sb.append("Transaction - https://blockchain.info/tx/");
        sb.append(tx.getHashAsString());
        sb.append("\n");
        if (e.getAddress().length() > 36)
        {
            sb.append("Balance - https://1209k.com/addrgen/?balance=");
            sb.append(e.getAddress());
            sb.append("\n");
        }
        else
        {

            sb.append("Balance - https://blockchain.info/address/");
            sb.append(e.getAddress());
            sb.append("\n");
        }
        sb.append("Balance change: " + bal_change);

        return sb.toString();
    }

    private double getBitcoinIOReport(TopicEntry te, Transaction tx)
    {
        BigInteger delta = BigInteger.ZERO;

        for(TransactionInput in : tx.getInputs())
        {
            try
            {  
                Address a = server.getInterestTracker().getAddressForInput(in);
                if (a!=null)
                {
                    if (server.getInterestTracker().isAddressInEntry(a.toString(), te))
                    {
                        TransactionOutPoint out_p = in.getOutpoint();
                        Transaction src_tx = server.getLink().getTransaction(out_p.getHash().toString());
                        TransactionOutput out = src_tx.getOutput((int)out_p.getIndex());
                        delta = delta.subtract(BigInteger.valueOf(out.getValue().getValue()));
                    }
                }
                
            }
            catch(ScriptException e){}
            catch(org.json.JSONException e)
            {
                throw new RuntimeException(e);
            }


        }
        for(TransactionOutput out : tx.getOutputs())
        {
            try
            {   
                
                Address a = server.getInterestTracker().getAddressForOutput(out);
                if (a != null)
                {
                    if (server.getInterestTracker().isAddressInEntry(a.toString(), te))
                    {
                        delta = delta.add(BigInteger.valueOf(out.getValue().getValue()));
                    }
                }
            }
            catch(ScriptException e){}
        }

        return delta.doubleValue()/1e8;


    }
}
