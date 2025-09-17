package allseeingeye;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import net.minidev.json.JSONObject;

import java.time.ZonedDateTime;


public class ElasticReport
{
  public static final String elasticsearch_url="http://metrics.1209k.com:9200/";
  public static final String index_base="process-report";

  public static void report(String process_name, double success)
    throws Exception
  {
    
    SimpleDateFormat sdf=new SimpleDateFormat("yyyy.MM.dd");

    String url = String.format("%s%s-%s/_doc",elasticsearch_url,index_base,sdf.format(new Date()));
    //System.out.println("url: " + url);
    URL u = new URL(url);

    HttpURLConnection connection = (HttpURLConnection) u.openConnection();
    connection.setRequestMethod("POST");
    connection.setDoOutput(true);
    connection.setDoInput(true);
    connection.setInstanceFollowRedirects(false);

    connection.setRequestProperty("Content-Type", "application/json");

    JSONObject doc = new JSONObject();

    SimpleDateFormat sdf_iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

    doc.put("success", success);
    doc.put("timestamp", sdf_iso.format(new Date()));
    doc.put("time_ms", System.currentTimeMillis());
    doc.put("process", process_name);

    OutputStream wr = connection.getOutputStream ();
    wr.write(doc.toJSONString().getBytes());
    wr.flush();
    wr.close();

    int code = connection.getResponseCode();
    //System.out.println("POST code: " + code);

  }

}
