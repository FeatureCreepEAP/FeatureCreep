package asbestosstar.bootstrap.sm.util;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class NilMixinProxyTest {
    interface Api {
        byte[] transform(String name, byte[] bytes);
        default byte[] transform(ClassLoader loader, String name, byte[] bytes) {
            return transform(name, bytes);
        }
        default int version() { return 1; }
    }

    static class Transformer {
        String seen;
        byte[] output;
        public byte[] transformClassBytes(String name, String mapped, byte[] bytes) {
            seen = name;
            if (name.equals("bad.Target")) throw new IllegalArgumentException();
            return output;
        }
    }

    @Test
    void adaptsNilDefaultsAndPreservesInputOnNoChange() {
        Transformer transformer = new Transformer();
        Api proxy = (Api) MixinRuntimeCoordinator.nilProxy(Api.class, transformer);
        byte[] input = {1};
        assertEquals(1, proxy.version());
        assertEquals(proxy, proxy);
        assertEquals(System.identityHashCode(proxy), proxy.hashCode());
        assertSame(input, proxy.transform("nilloader.Agent", input));
        assertSame(input, proxy.transform("org/objectweb/asm/ClassWriter", input));
        assertNull(transformer.seen);
        assertSame(input, proxy.transform("test/Class", input));
        assertEquals("test.Class", transformer.seen);
        transformer.output = new byte[] {2};
        assertSame(transformer.output, proxy.transform(getClass().getClassLoader(), "test.Other", input));
        assertEquals("test.Other", transformer.seen);
        var failure = assertThrows(IllegalStateException.class, () -> proxy.transform("bad.Target", input));
        assertInstanceOf(IllegalArgumentException.class, failure.getCause());
    }
}
