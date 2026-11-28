package ru.fluxvisuals.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;

@IModule(name = "Item Physics", description = "Предметы лежат на земле без покачивания и вращения", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class ItemPhysics extends Module {
}
