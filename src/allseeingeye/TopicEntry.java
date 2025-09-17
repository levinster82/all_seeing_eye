package allseeingeye;

import java.sql.ResultSet;

import org.bitcoinj.core.Address;
import org.bitcoinj.core.NetworkParameters;
import java.util.HashSet;

public class TopicEntry
{
    private int id;
    private String address;
    private String topic;
    private String subject;
    private double min_care;

    public TopicEntry(ResultSet r)
        throws java.sql.SQLException
    {
        id = r.getInt("id");
        address = r.getString("address");
        topic = r.getString("topic");
        subject = r.getString("subject");
        min_care = r.getDouble("min_care");
    }

    public int getId(){return id;}
    public String getAddress(){return address;}
    public String getTopic(){return topic;}
    public String getSubject(){return subject;}
    public double getMinCare(){return min_care;}

    public String toString()
    {
        StringBuilder sb= new StringBuilder();

        sb.append(id);
        sb.append('|');
        sb.append(address);
        sb.append('|');
        sb.append(topic);
        sb.append('|');
        sb.append(subject);

        return sb.toString();
    }
    public boolean isValid()
    {
        return isBitcoinAddress(address) || isMasterPublicKey(address) || isHDPublicKey(address);
    }

    public static boolean isBitcoinAddress(String addr)
    {
        try
        {
            Address a = new Address(NetworkParameters.prodNet(), addr);
            return true;
        }
        catch(org.bitcoinj.core.AddressFormatException e)
        {
            return false;
        }
    }
    public static boolean isMasterPublicKey(String addr)
    {
        if (addr.length() != 128) return false;

        HashSet<Character> allow_set = new HashSet<Character>();
        for(char c='a'; c<='f'; c++)
        {
            allow_set.add(c);
        }
        for(char c='0'; c<='9'; c++)
        {
            allow_set.add(c);
        }

        for(int i=0; i<addr.length(); i++)
        {
            char c= addr.charAt(i);
            if (!allow_set.contains(c)) return false;
        }

        return true;
    }
    public static boolean isHDPublicKey(String addr)
    {
        if (addr.startsWith("multi,")) return true;
        if (addr.length() != 111) return false;
        if (!addr.startsWith("xpub")) return false;

        return true;
    }
}
