package dev.mantlekeep.portal.bff.apps;

import java.util.List;
import java.util.Optional;

/** The registry PORT: which children the shell hosts. Config today; scan or dialled later. */
public interface AppRegistry {

    List<ChildApp> apps();

    default Optional<ChildApp> find(String id) {
        return apps().stream().filter(app -> app.id().equals(id)).findFirst();
    }
}
