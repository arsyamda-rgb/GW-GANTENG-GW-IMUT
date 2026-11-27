package com.veyrion.wardrobe.util;

import java.lang.reflect.Method;

/** Pemanggilan method publik lewat reflection berdasarkan nama dan jumlah/tipe argumen. */
public final class Reflect {

    private Reflect() {
    }

    public static Object call(Object target, String name, Object... args) throws ReflectiveOperationException {
        Method m = find(target.getClass(), name, args);
        if (m == null) {
            throw new NoSuchMethodException(target.getClass().getName() + "#" + name + "/" + args.length);
        }
        try {
            m.setAccessible(true);
        } catch (RuntimeException ignored) {
            // method publik pada kelas publik tidak membutuhkan ini
        }
        return m.invoke(target, args);
    }

    public static Object callStatic(Class<?> cls, String name, Object... args) throws ReflectiveOperationException {
        Method m = find(cls, name, args);
        if (m == null) {
            throw new NoSuchMethodException(cls.getName() + "#" + name + "/" + args.length);
        }
        try {
            m.setAccessible(true);
        } catch (RuntimeException ignored) {
            // lihat di atas
        }
        return m.invoke(null, args);
    }

    private static Method find(Class<?> cls, String name, Object[] args) {
        for (Method m : cls.getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length) {
                continue;
            }
            Class<?>[] p = m.getParameterTypes();
            boolean ok = true;
            for (int i = 0; i < p.length; i++) {
                if (args[i] != null && !box(p[i]).isInstance(args[i])) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                return m;
            }
        }
        return null;
    }

    private static Class<?> box(Class<?> c) {
        if (!c.isPrimitive()) return c;
        if (c == int.class) return Integer.class;
        if (c == long.class) return Long.class;
        if (c == boolean.class) return Boolean.class;
        if (c == double.class) return Double.class;
        if (c == float.class) return Float.class;
        if (c == byte.class) return Byte.class;
        if (c == short.class) return Short.class;
        if (c == char.class) return Character.class;
        return c;
    }
}
