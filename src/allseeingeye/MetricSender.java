package allseeingeye;

import com.amazonaws.auth.BasicAWSCredentials;

import com.amazonaws.services.cloudwatch.AmazonCloudWatchClient;
import com.amazonaws.services.cloudwatch.model.PutMetricDataRequest;
import com.amazonaws.services.cloudwatch.model.MetricDatum;

import java.util.LinkedList;


public class MetricSender
{
    private AmazonCloudWatchClient cw;
    private EyeServer server;

    public MetricSender(EyeServer server)
    {  
        this.server = server;
        Config conf = server.getConfig();

        BasicAWSCredentials creds = new BasicAWSCredentials(conf.get("aws_sns_key"), conf.get("aws_sns_secret"));

        cw = new AmazonCloudWatchClient(creds);
        cw.setEndpoint("https://monitoring.us-west-1.amazonaws.com");
    }

    public void sendMetric(String name, double val)
    {

        PutMetricDataRequest req = new PutMetricDataRequest();
        req.setNamespace("allseeingeye");

        LinkedList<MetricDatum> lst = new LinkedList<MetricDatum>();

        MetricDatum md = new MetricDatum();

        md.setMetricName(name);
        md.setValue(val);
        lst.add(md);

        req.setMetricData(lst);
        cw.putMetricData(req);





    }


}
