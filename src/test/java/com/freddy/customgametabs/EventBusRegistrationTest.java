package com.freddy.customgametabs;

import net.runelite.client.eventbus.EventBus;
import org.junit.Test;

/** Use the actual RuneLite registration contract, not direct subscriber calls. */
public class EventBusRegistrationTest
{
    @Test
    public void pluginCanRegisterAllSubscribersWithRuneLite()
    {
        EventBus bus = new EventBus();
        CustomGameTabsPlugin plugin = new CustomGameTabsPlugin();
        bus.register(plugin);
        bus.unregister(plugin);
        bus.register(plugin);
        bus.unregister(plugin);
    }
}
