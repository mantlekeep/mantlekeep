package dev.mantlekeep.portal.bff.events;

import dev.mantlekeep.portal.bff.nav.PersonNav;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The live menu's bean, with the system clock here so a test hands it a movable one. */
@Configuration(proxyBeanMethods = false)
public class LiveMenuConfiguration {

    @Bean
    public PersonNavStreams personNavStreams(PersonNav personNav, ShellEventBroadcaster broadcaster) {
        return new PersonNavStreams(personNav, broadcaster, Clock.systemUTC());
    }
}
