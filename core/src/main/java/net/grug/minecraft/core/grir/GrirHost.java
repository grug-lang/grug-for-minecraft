package net.grug.minecraft.core.grir;

import java.util.List;

/**
 * What a generated class may call and what it may not, resolved at compile time.
 *
 * <p>grug-ir#45 makes the rule for a callee total: a name that starts with {@code _} is a local
 * function and becomes a static method of the generated class, so any other name is a host function
 * and has to come from here. A bare name the file does not declare is a host value with no
 * arguments, which is how {@code me} reaches the code. The interface is deliberately three things
 * only, so the generated {@code HostFunctions} of phase two can implement it without knowing that a
 * class writer exists: the name and its generic instance select an entry, the entry says its
 * parameters and return type for the type check, and it names the static method to invoke.
 */
public interface GrirHost {
    /** The host entry a call selects, or null when no host function has this name and instance. */
    Call resolve(String name, List<String> genericArguments);

    /** One static method a generated class can invoke. */
    interface Call {
        /** The storage classes of the call's arguments, in order. */
        List<GrirStorage> parameters();

        /** The storage class the call returns, or null for a host function that returns nothing. */
        GrirStorage returnType();

        /**
         * The internal name of the class that holds the method, such as {@code some/HostFunctions}.
         */
        String owner();

        /** The JVM name of the method, which is the grug name for every host function. */
        String name();

        /** The method descriptor, matching {@link #parameters()} and {@link #returnType()}. */
        String descriptor();
    }
}
