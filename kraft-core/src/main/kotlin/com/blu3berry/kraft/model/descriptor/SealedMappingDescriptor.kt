package com.blu3berry.kraft.model.descriptor

import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.blu3berry.kraft.config.AliasEmitMode
import com.blu3berry.kraft.model.TypeInfo

/** What one branch of a sealed mapping maps: decides what the generated `when` branch calls. */
enum class SealedBranchKind {
    /** Two concrete classes with a primary constructor: the subtype mapper is called. */
    CLASS,

    /** Two objects: the branch returns the target object. */
    OBJECT,

    /** Two enums: the enum mapper for the pair is called. */
    ENUM,

    /** Two sealed types: the inner sealed mapper is called. */
    SEALED,
}

/**
 * One paired subtype of a sealed mapping.
 *
 * @param source The direct subtype of the source sealed type.
 * @param target The direct subtype of the target sealed type it is paired with.
 * @param kind   What the branch maps; see [SealedBranchKind].
 */
data class SealedBranch(
    val source: KSClassDeclaration,
    val target: KSClassDeclaration,
    val kind: SealedBranchKind,
) {
    /** Same type on both sides (a type that implements both sealed interfaces): returned as is. */
    val isIdentity: Boolean
        get() = source.qualifiedName?.asString() == target.qualifiedName?.asString()
}

/**
 * Describes a sealed-to-sealed mapping declared via `@MapConfig`, `@MapFrom` or `@MapTo`.
 *
 * @param sourceType          The source sealed type.
 * @param targetType          The target sealed type.
 * @param branches            One per direct source subtype, in declaration order.
 * @param declaration         The declaration that carries the annotation; the KSP location for
 *                            diagnostics and an incremental-processing dependency.
 * @param aliasEmitMode       Per-mapper override for alias emission.
 * @param useGlobalConverters Whether `@KraftConverter` functions are consulted for branches.
 */
data class SealedMappingDescriptor(
    val sourceType: TypeInfo,
    val targetType: TypeInfo,
    val branches: List<SealedBranch>,
    val declaration: KSClassDeclaration,
    val aliasEmitMode: AliasEmitMode = AliasEmitMode.INHERIT,
    val useGlobalConverters: Boolean = true,
)
