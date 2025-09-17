package allseeingeye;

import org.bitcoinj.params.MainNetParams;
import org.bitcoinj.crypto.DeterministicKey;
import org.bitcoinj.crypto.HDKeyDerivation;
import org.bitcoinj.crypto.ChildNumber;

import org.bitcoinj.core.Address;
import org.bitcoinj.script.Script;
import org.bitcoinj.script.ScriptBuilder;
import org.bitcoinj.core.ECKey;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedList;

public class HDUtil
{


  public static ArrayList<String> getAddresses(String xpub, int chain, int idx) throws Exception
  {
    if (xpub.startsWith("xpub"))
    {


      DeterministicKey mPub = DeterministicKey.deserializeB58(xpub, MainNetParams.get());
      DeterministicKey chainKey = HDKeyDerivation.deriveChildKey(mPub, new ChildNumber(chain, false));

      ArrayList<String> ret = new ArrayList<String>();

      for(int i=0; i<idx; i++)
      {
        DeterministicKey addrKey = HDKeyDerivation.deriveChildKey(chainKey, new ChildNumber(i, false));

        Address addr = addrKey.toAddress(MainNetParams.get());

        ret.add(addr.toString());

      }

      return ret;
    }
    else if (xpub.startsWith("multi"))
    {
      if (xpub.equals("multi,vault17"))
        xpub="multi,2,xpub661MyMwAqRbcFv81fKWa4x2Ctr45eB9XJXM5N21EfHjKu2LsZCn8b55NfL6LLgTpmZE4zJyh7RWdbLxq5RgM8gjLBBQ2WekiG8nG8YzWSrn,xpub661MyMwAqRbcH3LbBUvbYQ3LpbHWsJT29rujsbQbHQuAeQL1g8B2PMHyfFBjCsDr2zgjvxL2KeJ1dPpmi62NKbAenJ6WJRJvh6UwDZ3n1BN,xpub6AsEqfFTB28x4XBQQ5ej1Rgx1RBTWSvNbjnHkCBSFhUsBF8h8BuQ3Q6LfUsqpWvnotUwVgWPUnG2xRCc2GTEqmafZZoNS2RQQfD4iDWqacT";
        
      int needed;
      List<DeterministicKey> chainKeys = new LinkedList<>();
      String[] strarr = xpub.split(",");
      needed=Integer.parseInt(strarr[1]);

      for(int i=2; i<strarr.length; i++)
      {
        DeterministicKey mPub = DeterministicKey.deserializeB58(strarr[i], MainNetParams.get());
        DeterministicKey chainKey = HDKeyDerivation.deriveChildKey(mPub, new ChildNumber(chain, false));
        chainKeys.add(chainKey);
      }

      ArrayList<String> ret = new ArrayList<String>();
      for (int i=0; i<idx; i++)
      {
        List<ECKey> pubkeys=new LinkedList<>();
        for(DeterministicKey chainKey : chainKeys)
        {
          DeterministicKey addrKey = HDKeyDerivation.deriveChildKey(chainKey, new ChildNumber(i, false));
          pubkeys.add(addrKey);
        }
        //Script script = new Script(Script.createMultiSigOutputScript(needed, pubkeys));
        Script script = ScriptBuilder.createP2SHOutputScript(needed, pubkeys);

        ret.add(Address.fromP2SHScript(MainNetParams.get(), script).toString());

      }
      return ret;



    }
    else throw new Exception("unknown address type " + xpub);
  }

  public static void main(String args[]) throws Exception
  {
    String mpk = args[0];
    int chain = Integer.parseInt(args[1]);
    int index = Integer.parseInt(args[2]);

    for(String s : getAddresses(mpk, chain, index))
    {
      System.out.println(s);
    }
  }

}
