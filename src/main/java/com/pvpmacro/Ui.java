
package com.pvpmacro;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

final class Ui {
    private Ui() {}

    static Object button(Object screen, String text, int x, int y, int w, int h, Runnable action) {
        try {
            Class<?> button = Class.forName("net.minecraft.client.gui.components.Button");
            Class<?> onPress = Class.forName("net.minecraft.client.gui.components.Button$OnPress");

            Object handler = Proxy.newProxyInstance(
                onPress.getClassLoader(),
                new Class<?>[]{onPress},
                (proxy, method, args) -> {
                    if (method.getName().equals("onPress")) {
                        try {
                            action.run();
                        } catch (RuntimeException e) {
                            PvpLog.info("menu action failed: " + e);
                        }
                        return null;
                    }
                    Class<?> r = method.getReturnType();
                    if (r == boolean.class) return false;
                    if (r == int.class) return 0;
                    return null;
                }
            );

            Object builder = button.getMethod("builder", Component.class, onPress)
                .invoke(null, Component.literal(text), handler);
            builder = Reflect.invoke(builder, "bounds", x, y, w, h);
            Object widget = Reflect.invoke(builder, "build");
            add(screen, widget);
            return widget;

        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot create a menu button: " + e, e);
        }
    }

    /**
     * NEW (1.2.0). A one-line text box (vanilla EditBox, built by reflection like the buttons) for naming presets. It is focused straight
     * away so typing works. Returns null if the game's EditBox could not be built; the caller then falls back to automatic names.
     */
    static Object editBox(Object screen, int x, int y, int w, int h, String initial, int maxLength) {
        try {
            Minecraft mc = Minecraft.getInstance();
            Object font = Reflect.field(mc, "font");
            Class<?> editBox = Class.forName("net.minecraft.client.gui.components.EditBox");
            Object box = null;
            for (java.lang.reflect.Constructor<?> c : editBox.getConstructors()) {
                Class<?>[] t = c.getParameterTypes();
                if (t.length == 6 && t[0].isInstance(font) && t[1] == int.class && t[2] == int.class && t[3] == int.class
                        && t[4] == int.class && t[5] == Component.class) {
                    box = c.newInstance(font, x, y, w, h, Component.literal("Name"));
                    break;
                }
            }
            if (box == null) throw new NoSuchMethodException("EditBox(Font,int,int,int,int,Component)");
            Reflect.invoke(box, "setMaxLength", maxLength);
            Reflect.invoke(box, "setValue", initial == null ? "" : initial);
            add(screen, box);
            try { Reflect.invoke(box, "setFocused", true); } catch (ReflectiveOperationException | RuntimeException e) { PvpLog.info("menu: text box focus (widget) failed: " + e); }
            for (java.lang.reflect.Method m : screen.getClass().getMethods()) {       // the screen has to know which child gets the key presses
                if (m.getName().equals("setFocused") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(box)) {
                    try { m.invoke(screen, box); } catch (ReflectiveOperationException | RuntimeException e) { PvpLog.info("menu: text box focus (screen) failed: " + e); }
                    break;
                }
            }
            return box;
        } catch (ReflectiveOperationException | RuntimeException e) {
            PvpLog.info("menu: cannot create a text box: " + e);
            return null;
        }
    }

    /** Text typed into a box made by editBox(). */
    static String getText(Object box) {
        try { return String.valueOf(Reflect.invoke(box, "getValue")); }
        catch (ReflectiveOperationException | RuntimeException e) { return ""; }
    }

    private static void add(Object screen, Object widget) throws ReflectiveOperationException {
        for (Class<?> c = screen.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals("addRenderableWidget")
                    && m.getParameterCount() == 1
                    && m.getParameterTypes()[0].isInstance(widget)) {
                    m.setAccessible(true);
                    m.invoke(screen, widget);
                    return;
                }
            }
        }
        throw new NoSuchMethodException("addRenderableWidget on " + screen.getClass().getName());
    }

    static void clear(Object screen) {
        try {
            for (Class<?> c = screen.getClass(); c != null; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getName().equals("clearWidgets") && m.getParameterCount() == 0) {
                        m.setAccessible(true);
                        m.invoke(screen);
                        return;
                    }
                }
            }
            PvpLog.info("menu: clearWidgets not found");
        } catch (ReflectiveOperationException e) {
            PvpLog.info("menu: clearWidgets failed: " + e);
        }
    }

    static void setLabel(Object widget, String text) {
        try {
            Reflect.invoke(widget, "setMessage", Component.literal(text));
        } catch (ReflectiveOperationException | RuntimeException e) {
            PvpLog.info("menu: setMessage failed: " + e);
        }
    }

    static void setLabel(Object widget, Component text) {
        try {
            Reflect.invoke(widget, "setMessage", text);
        } catch (ReflectiveOperationException | RuntimeException e) {
            PvpLog.info("menu: setMessage failed: " + e);
        }
    }

    static void setActive(Object widget, boolean active) {
        try {
            widget.getClass().getField("active").setBoolean(widget, active);
        } catch (ReflectiveOperationException | RuntimeException e) {
            PvpLog.info("menu: cannot set active: " + e);
        }
    }

    static void setScreen(Minecraft mc, Screen screen) {
        // 1.4.1: use Minecraft.setScreen(Screen) by its exact name. The old code took the FIRST method whose name merely contained "screen",
        // and in 26.2 that can be a different one (a crash report shows FriendsOverlayScreen being opened instead of the menu).
        for (Class<?> c = mc.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals("setScreen") && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Screen.class) {
                    try {
                        m.setAccessible(true);
                        m.invoke(mc, screen);
                        return;
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        PvpLog.info("menu: setScreen failed: " + e);
                        return;
                    }
                }
            }
        }
        PvpLog.info("menu: Minecraft.setScreen(Screen) not found");
    }
}
