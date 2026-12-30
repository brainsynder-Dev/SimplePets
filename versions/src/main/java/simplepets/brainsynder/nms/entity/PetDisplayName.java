package simplepets.brainsynder.nms.entity;

import org.bsdevelopment.pluginutils.text.Colorize;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import simplepets.brainsynder.api.entity.hostile.IEntityPhantomPet;
import simplepets.brainsynder.api.entity.misc.IAgeablePet;
import simplepets.brainsynder.api.entity.misc.IEntityControllerPet;
import simplepets.brainsynder.api.plugin.SimplePets;
import simplepets.brainsynder.api.plugin.config.ConfigOption;
import simplepets.brainsynder.api.plugin.utils.IPetUtilities;
import simplepets.brainsynder.api.user.PetUser;
import simplepets.brainsynder.nms.entity.branch.EntityCubeAbstractPet;
import simplepets.brainsynder.utils.Keys;

public class PetDisplayName {
    private final EntityPet entityPet;
    private TextDisplay textDisplay;
    private int updateTickCount = 0;

    public PetDisplayName(EntityPet entityPet) {
        this.entityPet = entityPet;
    }

    public static boolean isEnabled() {
        return ConfigOption.NAME_DISPLAY_ENABLED.get() && !String.join("", ConfigOption.NAME_DISPLAY_LAYOUT.get()).isBlank();
    }

    public void tick() {
        Entity pet = getEntity();
        if (!isPetValid(pet)) {
            remove();
            return;
        }

        boolean enabled = isEnabled();
        updateName(pet, enabled);
        if (!enabled) {
            remove();
            return;
        }

        String layout = String.join("\n", ConfigOption.NAME_DISPLAY_LAYOUT.get());
        Location location = pet.getLocation().add(0, getPetHeight(pet) + 0.25 + ConfigOption.NAME_DISPLAY_HEIGHT_OFFSET.get(), 0);

        if ((textDisplay == null) || !textDisplay.isValid()) textDisplay = spawnTextDisplay(location, layout);

        textDisplay.teleport(location);
        updateTickCount++;
        if (updateTickCount >= 20) {
            updateTickCount = 0;
            updateTextDisplay(textDisplay, layout);
        }

        for (Player player : pet.getWorld().getPlayers()) toggleVisibility(player, canSeeDisplayName(player, pet));
    }

    public void remove() {
        if (textDisplay != null) textDisplay.remove();

        textDisplay = null;
    }

    private boolean isPetValid(Entity pet) {
        PetUser petUser = entityPet.getPetUser();
        return (pet != null) && !pet.isDead() && pet.isValid() && !entityPet.isRemoved() && (petUser != null) && (petUser.getPlayer() != null) && petUser.getPlayer().isOnline();
    }

    private void updateName(Entity pet, boolean enabled) {
        boolean visible = entityPet.isNameVisible() && !enabled;
        if (pet.isCustomNameVisible() != visible) pet.setCustomNameVisible(visible);
        if (enabled) {
            if (pet.getCustomName() != null) pet.setCustomName(null);
            return;
        }

        if (pet.getCustomName() == null) entityPet.getPetName().ifPresent(pet::setCustomName);
    }

    private TextDisplay spawnTextDisplay(Location location, String layout) {
        return location.getWorld().spawn(location, TextDisplay.class, spawnedDisplay -> {
            spawnedDisplay.getPersistentDataContainer().set(Keys.NAME_DISPLAY, PersistentDataType.INTEGER, 1);
            spawnedDisplay.setPersistent(false);
            spawnedDisplay.setVisibleByDefault(false);
            spawnedDisplay.setTeleportDuration(1);
            updateTextDisplay(spawnedDisplay, layout);
        });
    }

    private void updateTextDisplay(TextDisplay display, String layout) {
        int brightness = ConfigOption.NAME_DISPLAY_BRIGHTNESS.get();
        float scale = ConfigOption.NAME_DISPLAY_SCALE.get().floatValue();

        display.setText(formatLayout(layout));
        display.setLineWidth(ConfigOption.NAME_DISPLAY_LINE_WIDTH.get());
        display.setDefaultBackground(ConfigOption.NAME_DISPLAY_DEFAULT_BACKGROUND.get());
        display.setBackgroundColor(getBackgroundColor());
        display.setTextOpacity((byte) Math.clamp(ConfigOption.NAME_DISPLAY_TEXT_OPACITY.get(), 0, 255));
        display.setShadowed(ConfigOption.NAME_DISPLAY_SHADOW.get());
        display.setSeeThrough(ConfigOption.NAME_DISPLAY_SEE_THROUGH.get());
        display.setAlignment(parseEnum(TextDisplay.TextAlignment.class, ConfigOption.NAME_DISPLAY_ALIGNMENT.get(), TextDisplay.TextAlignment.CENTER));
        display.setBillboard(parseEnum(Display.Billboard.class, ConfigOption.NAME_DISPLAY_BILLBOARD.get(), Display.Billboard.CENTER));
        display.setViewRange(ConfigOption.NAME_DISPLAY_VIEW_RANGE.get().floatValue());
        display.setBrightness((brightness < 0) ? null : new Display.Brightness(Math.min(brightness, 15), Math.min(brightness, 15)));
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
    }

    private boolean canSeeDisplayName(Player player, Entity pet) {
        double viewDistance = 64 * ConfigOption.NAME_DISPLAY_VIEW_RANGE.get();
        if (((pet instanceof LivingEntity livingEntity) && livingEntity.isInvisible()) || !pet.getPassengers().isEmpty()) return false;
        if (player.getLocation().distanceSquared(pet.getLocation()) > (viewDistance * viewDistance)) return false;
        if (entityPet.isNameVisible()) return true;

        double interactionRange = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE).getValue();
        RayTraceResult rayTraceResult = player.getWorld().rayTrace(player.getEyeLocation(), player.getEyeLocation().getDirection(), interactionRange, FluidCollisionMode.NEVER, true, 0, pet::equals);

        return (rayTraceResult != null) && pet.equals(rayTraceResult.getHitEntity());
    }

    private void toggleVisibility(Player player, boolean visible) {
        if (visible) {
            player.showEntity(SimplePets.getPlugin(), textDisplay);
            return;
        }

        player.hideEntity(SimplePets.getPlugin(), textDisplay);
    }

    private Entity getEntity() {
        if (entityPet instanceof IEntityControllerPet controllerPet) return controllerPet.getVisibleEntity().getEntity();

        return entityPet.getEntity();
    }

    private double getPetHeight(Entity pet) {
        if (entityPet instanceof IEntityControllerPet) return pet.getHeight();

        double height = entityPet.getType().getDimensions().height() * entityPet.getPetScale();
        if (entityPet instanceof EntityCubeAbstractPet cubePet) height *= cubePet.getSize();
        if (entityPet instanceof IEntityPhantomPet phantomPet) height *= 1 + (0.15 * phantomPet.getSize());
        if ((entityPet instanceof IAgeablePet ageablePet) && ageablePet.isBabySafe()) height *= 0.5;

        return height;
    }

    private Color getBackgroundColor() {
        String hexColor = ConfigOption.NAME_DISPLAY_BACKGROUND_COLOR.get();
        Color backgroundColor = hexColor.matches("#[0-9a-fA-F]{6}") ? Colorize.hex2Color(hexColor) : Color.BLACK;

        return backgroundColor.setAlpha(Math.clamp(ConfigOption.NAME_DISPLAY_BACKGROUND_OPACITY.get(), 0, 255));
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumClass, String value, E fallback) {
        try {
            return Enum.valueOf(enumClass, value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }

    private String formatLayout(String layout) {
        IPetUtilities utilities = SimplePets.getPetUtilities();
        String placeholderText = utilities.handlePlaceholders(entityPet.getPetUser(), entityPet, null, layout);

        return Colorize.translateBungeeHex(utilities.handlePlaceholderAPI(entityPet.getPetUser().getPlayer(), placeholderText));
    }
}
