

package allseeingeye;

import java.util.ArrayList;
import java.util.Scanner;

public class HDLoad
{
    private LRUCache<String, ArrayList<String> > cache_chain;

    public HDLoad()
    {
        cache_chain = new LRUCache<String, ArrayList<String> >(1024);
    }

    public ArrayList<String> loadAddresses(String mpk, int chain, int count)
    {
        String key = mpk + "/" + chain + "/" + count;
        
        synchronized(cache_chain)
        {
            ArrayList<String> lst = cache_chain.get(key);
            if (lst != null) return lst;
        }

        ArrayList<String> lst = readLoadAddresses(mpk, chain, count);
        //ArrayList<String> lst = new ArrayList<String>();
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
          return HDUtil.getAddresses(mpk, chain, count);
          /*

          String cmd[] =new String[4];
          ArrayList<String> lst = new ArrayList<String>();

            cmd[0]="bin/sx-tool.sh";
            cmd[1]=mpk;
            cmd[2]="" + chain;
            cmd[3]="" + count;

            Process proc = Runtime.getRuntime().exec(cmd);

            Scanner scan = new Scanner(proc.getInputStream());


            while(scan.hasNextLine())
            {
                String a = scan.nextLine();
                lst.add(a);
            }

          return lst;*/
        }
        catch(Exception e)
        {
            throw new RuntimeException(e);
        }


        
    }

}
