

package allseeingeye;

import java.util.ArrayList;
import java.util.Scanner;

public class ElectrumLoad
{
    private LRUCache<String, ArrayList<String> > cache_chain;

    public ElectrumLoad()
    {
        cache_chain = new LRUCache<String, ArrayList<String> >(1024);
    }

    public ArrayList<String> loadAddresses(String mpk, int chain, int count)
    {
        String key = mpk +"/" + chain + "/" + count;
        
        synchronized(cache_chain)
        {
            ArrayList<String> lst = cache_chain.get(key);
            if (lst != null) return lst;
        }

        ArrayList<String> lst = readLoadAddresses(mpk, chain, count);
        synchronized(cache_chain)
        {
            cache_chain.put(key, lst);
        }
        return lst;
    }


    public ArrayList<String> readLoadAddresses(String mpk, int chain, int count)
    {
        try
        {

        String cmd[] =new String[4];
        cmd[0]="/eye/addrgen.git/python/gen.py";
        cmd[1]=mpk;
        cmd[2]="" + chain;
        cmd[3]="" + count;

        Process proc = Runtime.getRuntime().exec(cmd);

        Scanner scan = new Scanner(proc.getInputStream());

        ArrayList<String> lst = new ArrayList<String>();

        while(scan.hasNextLine())
        {
            String a = scan.nextLine();
            lst.add(a);
        }

        return lst;
        }
        catch(Exception e)
        {
            throw new RuntimeException(e);
        }


        
    }

}
