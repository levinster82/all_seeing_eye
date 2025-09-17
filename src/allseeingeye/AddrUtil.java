package allseeingeye;

import org.bitcoinj.core.Transaction;
import org.bitcoinj.core.TransactionInput;
import org.bitcoinj.core.TransactionOutput;
import org.bitcoinj.core.TransactionOutPoint;
import org.bitcoinj.core.Address;
import org.bitcoinj.core.Coin;
import org.bitcoinj.core.NetworkParameters;
import java.security.MessageDigest;

public class AddrUtil
{
  public static String getScriptHashForAddressString(NetworkParameters params, String str)
  {
		return getHexString(getScriptHashForAddress(params, str));
  }

    public static String getHexString(byte[] data)
    {
        StringBuilder sb = new StringBuilder();
        for(byte b : data)
        {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }


  public static byte[] getScriptHashForAddress(NetworkParameters params, String str)
  {
    Address addr = Address.fromBase58(params, str);
    Transaction tx= new Transaction(params);

    TransactionOutput tx_out = new TransactionOutput(params, tx, Coin.CENT, addr);

    return getScriptHashForOutput(tx_out);
  }

  public static byte[] getScriptHashForOutput(TransactionOutput out)
  {
		return reverse(SHA256BIN(out.getScriptBytes()));
  }

  public static byte[] reverse(byte[] in)
  {
    byte b[]=in;
    byte o[]=new byte[b.length];

    for(int i=0; i<b.length; i++)
    {
      o[i]=b[b.length-1-i];
    }
    return o;
  }

  public static byte[] SHA256BIN(byte[] in)
  {
    try
    {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      md.update(in);
      return md.digest();
    }
		catch (java.security.NoSuchAlgorithmException e)
		{
				throw new RuntimeException(e);
		}

  }

}
