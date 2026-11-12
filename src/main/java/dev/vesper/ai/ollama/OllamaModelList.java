package dev.vesper.ai.ollama;

import com.google.gson.annotations.SerializedName;
import java.util.List;

/**
 * Deserialized response from Ollama /api/tags endpoint.
 */
public record OllamaModelList(List<OllamaModelItem> models) {
	public record OllamaModelItem(
		String name,
		@SerializedName("modified_at") String modifiedAt,
		long size,
		String digest
	) {
	}

	public boolean hasModel(String targetModel) {
		if (models == null || targetModel == null) {
			return false;
		}
		String target = targetModel.trim().toLowerCase();
		for (OllamaModelItem item : models) {
			if (item.name() != null) {
				String name = item.name().toLowerCase();
				if (name.equals(target) || name.startsWith(target + ":") || target.startsWith(name + ":")) {
					return true;
				}
			}
		}
		return false;
	}
}

