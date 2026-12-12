package dev.mantlekeep.portal.bff;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** The neutral portal the library's tests run in: what an app's main gives the library, with no portal of its own. */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class TestPortalApplication {
}
