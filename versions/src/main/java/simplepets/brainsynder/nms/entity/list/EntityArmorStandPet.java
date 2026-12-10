package simplepets.brainsynder.nms.entity.list;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.bsdevelopment.nbt.StorageBase;
import org.bsdevelopment.nbt.StorageTagCompound;
import org.bsdevelopment.nbt.StorageTagString;
import org.bsdevelopment.pluginutils.PluginUtilities;
import org.bsdevelopment.pluginutils.inventory.ItemBuilder;
import org.bsdevelopment.pluginutils.libs.json.JsonObject;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.util.EulerAngle;
import simplepets.brainsynder.api.entity.ambient.IEntityArmorStandPet;
import simplepets.brainsynder.api.entity.misc.IEntityControllerPet;
import simplepets.brainsynder.api.other.ParticleHandler;
import simplepets.brainsynder.api.pet.CommandReason;
import simplepets.brainsynder.api.pet.PetType;
import simplepets.brainsynder.api.plugin.SimplePets;
import simplepets.brainsynder.api.user.PetUser;
import simplepets.brainsynder.nms.EntitySelector;
import simplepets.brainsynder.nms.entity.special.EntityControllerPet;
import simplepets.brainsynder.nms.helper.VersionHelper;
import simplepets.brainsynder.utils.Utilities;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Function;

import static simplepets.brainsynder.api.pet.PetDataRegistry.SILENT;
import static simplepets.brainsynder.api.pet.PetDataRegistry.VISIBLE;

public class EntityArmorStandPet extends ArmorStand implements IEntityArmorStandPet {

    private boolean isSpecial = false;
    private Map<String, StorageTagCompound> additional;
    private EntityControllerPet pet;
    private Location previus;
    private boolean moving = false;
    private boolean visible = true;
    private boolean store = true;
    private boolean minime = false;
    private boolean frozen = false;
    private boolean isGlowing = false;
    private ChatColor glowColor = ChatColor.WHITE;
    private PetUser user;
    // private AnimationController walking = null; TODO: I disabled the animations
    private boolean restricted;
    private final List<ItemStack> cachedItems = new ArrayList<>();

    public EntityArmorStandPet(ServerLevel world) {
        super(EntitySelector.ARMOR_STAND, world);
    }

    public EntityArmorStandPet(EntityControllerPet pet, PetUser user) {
        super(EntitySelector.ARMOR_STAND, pet.level());
        this.pet = pet;
        this.user = user;
        this.additional = new HashMap<>();
        // walking = new AnimationController(this, AnimationManager.WALKING_ANIMATION); TODO: I disabled the animations
    }

    @Override
    public void fetchPetDebugInformation(JsonObject debugInfo) {
        debugInfo.set("small", isSmallStand());
        debugInfo.set("clone", isOwner());
        debugInfo.set("restricted", isRestricted());
    }

    @Override
    public EntityType<?> getType() {
        return EntitySelector.ARMOR_STAND;
    }

    public static EntityArmorStandPet spawn(Location location, EntityControllerPet pet) {
        EntityArmorStandPet stand = new EntityArmorStandPet(pet, pet.getPetUser());
        stand.setPos(location.getX(), location.getY(), location.getZ());
        stand.setBasePlateVisibility(false);
        stand.setArmsVisibile(true);
        VersionHelper.VERSION_TRANSLATOR.setInvulnerable(stand, true);
        stand.persist = true;
        stand.setSpecial(true);
        stand.setInvisible(false);
        VersionHelper.addEntity(((CraftWorld) location.getWorld()).getHandle(), stand, CreatureSpawnEvent.SpawnReason.CUSTOM);
        pet.setIgnoreVanish(true);
        PluginUtilities.getScheduler().runTaskLater(() -> stand.getBukkitEntity().setGravity(true), 60);
        return stand;
    }

    @Override
    public org.bukkit.entity.EntityType getPetEntityType() {
        return org.bukkit.entity.EntityType.ARMOR_STAND;
    }

    @Override
    public boolean isFrozen() {
        return isFullyFrozen();
    }

    @Override
    public void setFrozen(boolean frozen) {
        this.frozen = frozen;
        setTicksFrozen(frozen ? 150 : 0);
    }

    @Override
    public void move(MoverType enummovetype, Vec3 vec3d) {
        super.move(enummovetype, vec3d);
        // walking.cycleFrame(); TODO: I disabled the animations
    }

    @Override
    public boolean isPetVisible() {
        return visible;
    }

    @Override
    public void setPetVisible(boolean visible) {
        this.visible = visible;
        setInvisible(!visible);
    }

    @Override
    public boolean isPetSilent() {
        return pet.isPetSilent();
    }

    @Override
    public void setPetSilent(boolean silent) {
        pet.setPetSilent(silent);
        setSilent(silent);
    }

    @Override
    public void setGlowColor(ChatColor glowColor) {
        if (this.glowColor == glowColor) return; // No need for redundant setting

        this.glowColor = glowColor;
    }

    @Override
    public ChatColor getGlowColor() {
        return glowColor;
    }

    /**
     * Runs per-tick
     *
     * Search for: this.world.methodProfiler.a("entityBaseTick");
     * Class: Entity
     */
    @Override
    public void tick() {
        super.tick();
        Entity bukkitEntity = this.getBukkitEntity();
        if ((this.pet == null)
                || (pet.getBukkitEntity().isDead())
                || (!pet.getBukkitEntity().isValid())) {
            VersionHelper.killEntity(this, (ServerLevel) level());
            return;
        }

        // Handles all other Pet Tasks...
        if (user == null
                || user.getPlayer() == null
                || !user.getPlayer().isOnline()
                || !user.hasPet(PetType.ARMOR_STAND)) {
            if (bukkitEntity != null)
                bukkitEntity.remove();
            return;
        }

        // Handles Armor copying
        if (getPetUser().getPlayer().isValid()) {
            if (!getPetUser().getPlayer().isDead()) {
                // If cloning the user
                if (minime) {
                    handleCloning();
                }
            }
        }

        if (this.frozen && (getTicksFrozen() < 140)) setTicksFrozen(150);

        // Handles Limb movement
        if (getEntity().isInsideVehicle()) {
            // walking.reset(); TODO: I disabled the animations
            this.yBodyRot = this.yHeadRot = getPetUser().getPlayer().getLocation().getYaw();
            setRightLegAngle(new EulerAngle(-1.553343034274955D, 0.13962634015954636D, 0.0D));
            setLeftLegAngle(new EulerAngle(-1.5009831567151235D, -0.12217304763960307D, 0.0D));
            return;
        }

        if (previus != null) moving = (previus.getX() != getEntity().getLocation().getX()) || (previus.getZ() != getEntity().getLocation().getZ());
        if (store) previus = getEntity().getLocation();

        store = !store;
        if (!moving) {
            // walking.reset(); TODO: I disabled the animations

            setLeftLegAngle(new EulerAngle(0.0D, 0.0D, 0.0D));
            setRightLegAngle(new EulerAngle(0.0D, 0.0D, 0.0D));
            setLeftArmAngle(new EulerAngle(0.0D, 0.0D, 0.0D));
            setRightArmAngle(new EulerAngle(0.0D, 0.0D, 0.0D));
        }

        // Updates the size of the controller
        if (pet.isBaby() != isSmallStand()) pet.setBaby(isSmallStand());
        if (isInvisible()) {
            if (!isGlowing) glowHandler(getPetUser().getPlayer(), true);
        } else {
            if (isGlowing) glowHandler(getPetUser().getPlayer(), false);
        }
    }

    private void glowHandler(Player player, boolean glow) {
        try {
            Entity entity = getEntity();
            if (this instanceof IEntityControllerPet) {
                entity = ((IEntityControllerPet) this).getVisibleEntity().getEntity();
            }
            isGlowing = glow;
        } catch (Exception ignored) {}
    }

    @Override
    public void teleportToOwner() {
        user.getUserLocation().ifPresent(location -> {
            setPos(location.getX(), location.getY(), location.getZ());
            pet.setPos(location.getX(), location.getY(), location.getZ());
            SimplePets.getPetUtilities().runPetCommands(CommandReason.TELEPORT, user, getPetType());
            SimplePets.getParticleHandler().sendParticle(ParticleHandler.Reason.TELEPORT, user.getPlayer(), location);
        });
    }

    @Override
    public void handleAdditionalStorage(String pluginKey, Function<StorageTagCompound, StorageTagCompound> compound) {
        additional.put(pluginKey, compound.apply(additional.getOrDefault(pluginKey, new StorageTagCompound())));
    }

    @Override
    public UUID getOwnerUUID() {
        return user.getOwnerUUID();
    }

    @Override
    public PetUser getPetUser() {
        return user;
    }

    @Override
    public PetType getPetType() {
        return PetType.ARMOR_STAND;
    }

    @Override
    public org.bukkit.entity.ArmorStand getEntity() {
        return (org.bukkit.entity.ArmorStand) this.getBukkitEntity();
    }

    @Override
    public boolean attachOwner() {
        ejectPassengers();
        var owner = user.getPlayer();
        if (owner != null) {
            SimplePets.getPetUtilities().runPetCommands(CommandReason.RIDE, user, getPetType());
            return this.getBukkitEntity().addPassenger(owner);
        }
        return false;
    }

    @Override
    public StorageTagCompound asCompound() {
        StorageTagCompound object = pet.asCompound();
        object.setBoolean("small", isSmallStand());
        object.setBoolean("clone", isOwner());
        object.setBoolean("restricted", restricted);
        object.setEnum("glow-color", getGlowColor());
        if (!isPetVisible()) object.setBoolean(VISIBLE.namespace(), !isPetVisible());

        StorageTagCompound items = new StorageTagCompound();
        if (getHeadItem() != null) items.setTag("head", parseItem(getHeadItem()));
        if (getBodyItem() != null) items.setTag("body", parseItem(getBodyItem()));
        if (getLegItem() != null) items.setTag("legs", parseItem(getLegItem()));
        if (getFootItem() != null) items.setTag("boots", parseItem(getFootItem()));
        if (getLeftArmItem() != null) items.setTag("left_arm", parseItem(getLeftArmItem()));
        if (getRightArmItem() != null) items.setTag("right_arm", parseItem(getRightArmItem()));
        if (!items.hasNoTags()) object.setTag("items", items);

        if (!additional.isEmpty()) {
            StorageTagCompound additional = new StorageTagCompound();
            this.additional.forEach(additional::setTag);
            object.setTag("additional", additional);
        }

        return object;
    }

    @Override
    public void applyCompound(StorageTagCompound object) {
        if (object.hasKey("glow-color")) setGlowColor(object.getEnum("glow-color", ChatColor.class, ChatColor.WHITE));
        if (object.hasKey("restricted")) setRestricted(object.getBoolean("restricted"));
        if (object.hasKey("small")) setSmallStand(object.getBoolean("small"));
        if (object.hasKey("clone")) setOwner(object.getBoolean("clone"));
        if (object.hasKey("invisible")) setPetVisible(!object.getBoolean("invisible"));
        if (object.hasKey(VISIBLE.namespace())) setPetVisible(object.getBoolean(VISIBLE.namespace()));
        if (object.hasKey(SILENT.namespace())) setSilent(object.getBoolean(SILENT.namespace()));
        if (object.hasKey("items")) {
            StorageTagCompound items = object.getCompoundTag("items");
            if (items.hasKey("head")) setHeadItem(parseString(items.getTag("head")));
            if (items.hasKey("body")) setBodyItem(parseString(items.getTag("body")));
            if (items.hasKey("legs")) setLegItem(parseString(items.getTag("legs")));
            if (items.hasKey("boots")) setFootItem(parseString(items.getTag("boots")));
            if (items.hasKey("left_arm")) setLeftArmItem(parseString(items.getTag("left_arm")));
            if (items.hasKey("right_arm")) setRightArmItem(parseString(items.getTag("right_arm")));
        }

        if (object.hasKey("additional")) {
            StorageTagCompound additional = object.getCompoundTag("additional");
            additional.getKeySet().forEach(pluginKey -> this.additional.put(pluginKey, additional.getCompoundTag(pluginKey)));
        }
        pet.applyCompound(object);
    }

    @Override
    public double getPetScale() {
        return getAttribute(Attributes.SCALE).getValue();
    }

    @Override
    public void setPetScale(double scale) {
        getAttribute(Attributes.SCALE).setBaseValue(scale);
    }

    @Override
    public boolean isFullSize() {
        // Checks scale to see if its 1.0 (default size)
        return getPetScale() == 1.0;
    }

    @Override
    public Optional<String> getPetName() {
        return Optional.empty();
    }

    @Override
    public void setPetName(String name) {
        pet.setPetName(name);
    }

    @Override
    public boolean isSmallStand() {
        return super.isSmall();
    }

    @Override
    public void setSmallStand(boolean flag) {
        super.setSmall(flag);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entitytrackerentry) {
        return VersionHelper.VERSION_TRANSLATOR.getAddEntityPacket(this, entitytrackerentry, EntitySelector.ARMOR_STAND, VersionHelper.getPosition(this));
    }

    @Override
    public boolean isOwner() {
        return minime;
    }

    @Override
    public void setOwner(boolean flag) {
        minime = flag;
        if (flag) {
            cachedItems.add(checkItem(getHeadItem()));
            cachedItems.add(checkItem(getBodyItem()));
            cachedItems.add(checkItem(getLegItem()));
            cachedItems.add(checkItem(getFootItem()));
            cachedItems.add(checkItem(getRightArmItem()));
            cachedItems.add(checkItem(getLeftArmItem()));
            handleCloning();
        } else if (cachedItems.size() > 5) {
            setHeadItem(cachedItems.get(0));
            setBodyItem(cachedItems.get(1));
            setLegItem(cachedItems.get(2));
            setFootItem(cachedItems.get(3));
            setRightArmItem(cachedItems.get(4));
            setLeftArmItem(cachedItems.get(5));
            cachedItems.clear();
        }
    }

    @Override
    public void setHeadItem(ItemStack item) {
        setSlot(EquipmentSlot.HEAD, item);
    }
    @Override
    public void setBodyItem(ItemStack item) {
        setSlot(EquipmentSlot.CHEST, item);
    }
    @Override
    public void setLegItem(ItemStack item) {
        setSlot(EquipmentSlot.LEGS, item);
    }
    @Override
    public void setFootItem(ItemStack item) {
        setSlot(EquipmentSlot.FEET, item);
    }
    @Override
    public void setLeftArmItem(ItemStack item) {
        setSlot(EquipmentSlot.OFFHAND, item);
    }
    @Override
    public void setRightArmItem(ItemStack item) {
        setSlot(EquipmentSlot.MAINHAND, item);
    }

    @Override
    public boolean isRestricted() {
        return restricted;
    }

    @Override
    public void setRestricted(boolean flag) {
        restricted = flag;
    }

    @Override
    public ItemStack getHeadItem() {
        return getItems(EquipmentSlot.HEAD);
    }
    @Override
    public ItemStack getBodyItem() {
        return getItems(EquipmentSlot.CHEST);
    }
    @Override
    public ItemStack getLegItem() {
        return getItems(EquipmentSlot.LEGS);
    }
    @Override
    public ItemStack getFootItem() {
        return getItems(EquipmentSlot.FEET);
    }
    @Override
    public ItemStack getLeftArmItem() {
        return getItems(EquipmentSlot.OFFHAND);
    }
    @Override
    public ItemStack getRightArmItem() {
        return getItems(EquipmentSlot.MAINHAND);
    }

    public void setSpecial(boolean isSpecial) {this.isSpecial = isSpecial; }

    @Override
    public void setHeadAngle(EulerAngle angle) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setHeadPose(angle);
    }

    @Override
    public void setBodyAngle(EulerAngle angle) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setBodyPose(angle);
    }

    @Override
    public void setLeftArmAngle(EulerAngle angle) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setLeftArmPose(angle);
    }

    @Override
    public void setRightArmAngle(EulerAngle angle) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setRightArmPose(angle);
    }

    @Override
    public void setLeftLegAngle(EulerAngle angle) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setLeftLegPose(angle);
    }

    @Override
    public void setRightLegAngle(EulerAngle angle) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setRightLegPose(angle);
    }

    @Override
    public EulerAngle getHeadAngle() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).getHeadPose();
    }

    @Override
    public EulerAngle getBodyAngle() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).getBodyPose();
    }

    @Override
    public EulerAngle getLeftArmAngle() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).getLeftArmPose();
    }

    @Override
    public EulerAngle getRightArmAngle() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).getRightArmPose();
    }

    @Override
    public EulerAngle getLeftLegAngle() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).getLeftLegPose();
    }

    @Override
    public EulerAngle getRightLegAngle() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).getRightLegPose();
    }

    @Override
    public void setBasePlateVisibility(boolean flag) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setBasePlate(flag);
    }

    @Override
    public boolean hasBasePlateVisibility() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).hasBasePlate();
    }

    @Override
    public boolean hasArmsVisibile() {
        return ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).hasArms();
    }

    @Override
    public void setArmsVisibile(boolean flag) {
        ((org.bukkit.entity.ArmorStand)this.getBukkitEntity()).setArms(flag);
    }

    public ItemStack getItems(EquipmentSlot enumitemslot) {
        return CraftItemStack.asBukkitCopy(super.getItemBySlot(enumitemslot));
    }

    public void setSlot(EquipmentSlot enumitemslot, ItemStack itemstack) {
        VersionHelper.setItemSlot(this, enumitemslot, CraftItemStack.asNMSCopy(itemstack), false);
    }

    private ItemStack checkItem(ItemStack item) {
        if (item == null) return new ItemStack(Material.AIR);
        if (item.getType() == Material.AIR) return new ItemStack(Material.AIR);
        return item;
    }

    private StorageTagCompound parseItem (ItemStack stack) {
        return VersionHelper.fromItemStack(stack);
    }

    private ItemStack parseString (StorageBase base) {
        if (base instanceof StorageTagCompound) {
            return VersionHelper.toItemStack((StorageTagCompound) base);
        }else if (base instanceof StorageTagString){
            String string = ((StorageTagString) base).getString();
            YamlConfiguration config = new YamlConfiguration();
            try {
                config.loadFromString(Utilities.decodeBase64(string));
            } catch (IllegalArgumentException e1) {
                throw new UnsupportedOperationException(String.format("'%s' is not a valid item format", string));
            } catch (InvalidConfigurationException e1) {
                e1.printStackTrace();
            }
            return config.getItemStack("item");
        }
        throw new InputMismatchException("ArmorStand Pet item is not in the correct format, See: https://brainsynder.gitbook.io/simplepets/faq#how-can-i-make-it-so-the-armor-stand-has-items-when-it-spawns");
    }

    private void handleCloning() {
        PlayerInventory inventory = getPetUser().getPlayer().getInventory();
        ItemStack head = checkItem(inventory.getHelmet());
        ItemStack chest = checkItem(inventory.getChestplate());
        ItemStack legs = checkItem(inventory.getLeggings());
        ItemStack boots = checkItem(inventory.getBoots());
        ItemStack mainHand = checkItem(inventory.getItemInMainHand());
        ItemStack offHand = checkItem(inventory.getItemInOffHand());

        if (head.getType() == Material.AIR) {
            head = getSkull();
        }

        if (!getItems(EquipmentSlot.HEAD).isSimilar(head)) {
            setSlot(EquipmentSlot.HEAD, head);
        }

        if (chest.getType() == Material.AIR) {
            chest = ItemBuilder.of(Material.DIAMOND_CHESTPLATE).build();
        }

        if (!getItems(EquipmentSlot.CHEST).isSimilar(chest)) {
            setSlot(EquipmentSlot.CHEST, chest);
        }

        // hey this one doesn't have brackets
        if (legs.getType() == Material.AIR) {
            legs = ItemBuilder.of(Material.IRON_LEGGINGS).build();
        }

        if (!getItems(EquipmentSlot.LEGS).isSimilar(legs)) {
            setSlot(EquipmentSlot.LEGS, legs);
        }

        if (boots.getType() == Material.AIR) {
            boots = ItemBuilder.of(Material.GOLDEN_BOOTS).build();
        }

        if (!getItems(EquipmentSlot.FEET).isSimilar(boots)) {
            setSlot(EquipmentSlot.FEET, boots);
        }

        if (mainHand.getType() != Material.AIR) {
            if (!getItems(EquipmentSlot.MAINHAND).isSimilar(mainHand)) {
                setSlot(EquipmentSlot.MAINHAND, mainHand);
            }
        } else {
            setSlot(EquipmentSlot.MAINHAND, new ItemStack(Material.AIR));
        }

        if (offHand.getType() != Material.AIR) {
            if (!getItems(EquipmentSlot.OFFHAND).isSimilar(offHand)) {
                setSlot(EquipmentSlot.OFFHAND, offHand);
            }
        } else {
            setSlot(EquipmentSlot.OFFHAND, new ItemStack(Material.AIR));
        }
    }

    // TEMPORARY METHOD
    // Since skull fetching doesn't seem to be working properly, I've stuck in my own method from HeadsPlus. -TM
    public ItemStack getSkull() {
        // Allows textures to be instantly set; they aren't usually set with the UUID
        GameProfile profile = new GameProfile(getOwnerUUID(), getPetUser().getOwnerName());
        ItemStack item = ItemBuilder.of(Material.PLAYER_HEAD).build();
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        try {
            Method profileF = meta.getClass().getDeclaredMethod("setProfile", GameProfile.class);
            profileF.setAccessible(true);
            profileF.invoke(meta, profile);
            item.setItemMeta(meta);
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException noSuchFieldException) {
            // Print the stacktrace but continue without the texture
            noSuchFieldException.printStackTrace();
        }
        return item;
    }

    @Override
    public boolean isBurning() {
        return getBukkitEntity().isVisualFire();
    }

    @Override
    public void setBurning(boolean var) {
        getBukkitEntity().setVisualFire(var);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    protected boolean damageEntity0(DamageSource damagesource, float f) {
        return false;
    }

    // God damnit Spigot changing the method name...
    // See: https://tiny.bsdevelopment.org/spigot-changed-damage-method
    protected boolean actuallyHurt(DamageSource damagesource, float f) {
        return false;
    }

    // Method signature changed again
    // https://hub.spigotmc.org/stash/projects/SPIGOT/repos/craftbukkit/commits/764a541c5b5fd872ec3cacfc3d51d88e8599d569#nms-patches%2Fnet%2Fminecraft%2Fworld%2Fentity%2FEntityLiving.patch?t=872
    protected boolean actuallyHurt(DamageSource damageSource, float f, EntityDamageEvent event) {
        return false;
    }

    /**
     * These methods prevent pets from being saved in the worlds
     */
    @Override
    public boolean saveAsPassenger(ValueOutput output) {
        return false;
    }

    @Override
    public boolean save(ValueOutput output) {// Calls e
        return false;
    }

    @Override
    public void load(ValueInput input) {
    }
}
