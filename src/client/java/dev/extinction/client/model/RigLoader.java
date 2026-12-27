package dev.extinction.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.extinction.Extinction;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Turns the generated bone files in assets/extinction/dino_models into vanilla model layers. */
public final class RigLoader {
	private static final List<String> MODELS = List.of("velociraptor", "dilophosaurus", "tyrannosaurus", "triceratops", "stegosaurus", "brachiosaurus", "pteranodon", "dodo",
		"broodmother", "stonehide", "skytyrant", "omega_rex", "red_giant", "meteor", "boulder", "venom", "john_gleep", "gleep_saucer", "gleep_console", "gleep_earth", "katana", "saya", "kasa", "go_getter", "broccoli", "pepper", "marble");

	public static ModelLayerLocation layer(String name) {
		return new ModelLayerLocation(Extinction.id(name), "main");
	}

	public static void registerAll() {
		for (String name : MODELS) ModelLayerRegistry.registerModelLayer(layer(name), () -> load(name));
	}

	private static LayerDefinition load(String name) {
		String path = "/assets/extinction/dino_models/" + name + ".json";
		try (InputStream in = RigLoader.class.getResourceAsStream(path)) {
			if (in == null) throw new IOException("missing " + path);
			JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			MeshDefinition mesh = new MeshDefinition();
			Map<String, PartDefinition> parts = new HashMap<>();
			for (JsonElement element : json.getAsJsonArray("bones")) {
				JsonObject bone = element.getAsJsonObject();
				CubeListBuilder cubes = CubeListBuilder.create();
				for (JsonElement b : bone.getAsJsonArray("boxes")) {
					JsonObject box = b.getAsJsonObject();
					JsonArray uv = box.getAsJsonArray("uv"), o = box.getAsJsonArray("origin"), s = box.getAsJsonArray("size");
					cubes.texOffs(uv.get(0).getAsInt(), uv.get(1).getAsInt()).addBox(f(o, 0), f(o, 1), f(o, 2), f(s, 0), f(s, 1), f(s, 2));
				}
				JsonArray p = bone.getAsJsonArray("pivot"), r = bone.getAsJsonArray("rotation");
				PartDefinition parent = bone.get("parent").isJsonNull() ? mesh.getRoot() : parts.get(bone.get("parent").getAsString());
				String id = bone.get("name").getAsString();
				parts.put(id, parent.addOrReplaceChild(id, cubes, PartPose.offsetAndRotation(f(p, 0), f(p, 1), f(p, 2), f(r, 0) * Mth.DEG_TO_RAD, f(r, 1) * Mth.DEG_TO_RAD, f(r, 2) * Mth.DEG_TO_RAD)));
			}
			JsonArray size = json.getAsJsonArray("texture");
			return LayerDefinition.create(mesh, size.get(0).getAsInt(), size.get(1).getAsInt());
		} catch (IOException e) {
			throw new IllegalStateException("Cannot load dinosaur model " + name, e);
		}
	}

	private static float f(JsonArray array, int i) {
		return array.get(i).getAsFloat();
	}
}
