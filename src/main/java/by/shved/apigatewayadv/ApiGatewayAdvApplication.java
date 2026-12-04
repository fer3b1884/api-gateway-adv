package by.shved.apigatewayadv;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ApiGatewayAdvApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayAdvApplication.class, args);
    }

}
