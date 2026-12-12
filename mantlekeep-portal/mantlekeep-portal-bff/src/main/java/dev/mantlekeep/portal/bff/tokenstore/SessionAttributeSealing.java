package dev.mantlekeep.portal.bff.tokenstore;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.beans.factory.BeanClassLoaderAware;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializingConverter;

/**
 * Seals every session attribute Spring Session JDBC writes: the signed-in SecurityContext carries
 * the ID token, which must not sit readable in spring_session_attributes. A value that no longer
 * opens (a retired key) reads as absent, so the person simply signs in again.
 */
@Configuration(proxyBeanMethods = false)
public class SessionAttributeSealing implements BeanClassLoaderAware {

    private static final String CONTEXT = "spring-session-attribute";

    private ClassLoader classLoader = SessionAttributeSealing.class.getClassLoader();

    @Override
    public void setBeanClassLoader(ClassLoader beanClassLoader) {
        this.classLoader = beanClassLoader;
    }

    /** Spring Session JDBC picks up the conversion service by this bean name. */
    @Bean
    public ConversionService springSessionConversionService(TokenCipher tokenCipher) {
        SerializingConverter serialize = new SerializingConverter();
        DeserializingConverter deserialize = new DeserializingConverter(classLoader);
        GenericConversionService conversion = new GenericConversionService();
        conversion.addConverter(Object.class, byte[].class, attribute -> tokenCipher
                .seal(Base64.getEncoder().encodeToString(serialize.convert(attribute)), CONTEXT)
                .getBytes(StandardCharsets.UTF_8));
        conversion.addConverter(byte[].class, Object.class, stored -> open(tokenCipher, deserialize, stored));
        return conversion;
    }

    private static Object open(TokenCipher tokenCipher, DeserializingConverter deserialize, byte[] stored) {
        try {
            String serialized = tokenCipher.open(new String(stored, StandardCharsets.UTF_8), CONTEXT);
            return deserialize.convert(Base64.getDecoder().decode(serialized));
        } catch (TokenSealException e) {
            return null;
        }
    }
}
