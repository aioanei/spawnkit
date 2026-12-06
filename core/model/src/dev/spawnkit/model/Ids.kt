package dev.spawnkit.model

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

/** Identifies a [GameProject]. */
@JvmInline
@Serializable
public value class ProjectId(
    /** The identifier text, as stored in the document. */
    public val value: String,
)

/** Identifies a [Scene] within a project; unique among scenes. */
@JvmInline
@Serializable
public value class SceneId(
    /** The identifier text, as stored in the document. */
    public val value: String,
)

/** Identifies an [EntityInstance] within a project; unique among entities. */
@JvmInline
@Serializable
public value class EntityId(
    /** The identifier text, as stored in the document. */
    public val value: String,
)

/** Identifies a [Prefab] within a project. */
@JvmInline
@Serializable
public value class PrefabId(
    /** The identifier text, as stored in the document. */
    public val value: String,
)

/** Identifies an image or other asset referenced by visuals and tiles. */
@JvmInline
@Serializable
public value class AssetId(
    /** The identifier text, as stored in the document. */
    public val value: String,
)

/** Identifies a game variable such as a currency or counter. */
@JvmInline
@Serializable
public value class VariableId(
    /** The identifier text, as stored in the document. */
    public val value: String,
)

/** Identifies a [TileLayer] within a scene. */
@JvmInline
@Serializable
public value class LayerId(
    /** The identifier text, as stored in the document. */
    public val value: String,
)
