package dev.mantlekeep.portal.bff.proxy;

import java.net.http.HttpClient;
import org.springframework.boot.http.client.JdkClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.autoconfigure.ClientHttpRequestFactoryBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The client the proxy reaches children with speaks HTTP/1.1. The JDK client's default (HTTP/2) asks a
 * plain-http child to upgrade to h2c; a Node.js server (any Next.js child) drops the connection on that
 * request, so the BFF answered 502. Every other client setting (timeouts, no redirects) stays Boot's.
 */
@Configuration(proxyBeanMethods = false)
public class ChildHttpClientConfiguration {

    @Bean
    ClientHttpRequestFactoryBuilderCustomizer<JdkClientHttpRequestFactoryBuilder> childrenAreAskedHttp11() {
        return builder -> builder.withHttpClientCustomizer(http -> http.version(HttpClient.Version.HTTP_1_1));
    }
}
