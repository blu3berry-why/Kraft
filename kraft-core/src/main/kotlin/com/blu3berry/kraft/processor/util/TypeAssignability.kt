package com.blu3berry.kraft.processor.util

import com.google.devtools.ksp.symbol.Nullability
import com.blu3berry.kraft.model.TypeInfo

/**
 * `true` when a value of [source] can be assigned to [target] as is: the types are identical,
 * or [target] is the nullable form of [source] (roadmap #44: Kotlin accepts a `T` where a `T?`
 * is expected). A nullable [source] into a non-null [target] is never assignable.
 */
fun isAssignableAsIs(source: TypeInfo, target: TypeInfo): Boolean =
    source.ksType == target.ksType ||
        (target.ksType.nullability == Nullability.NULLABLE &&
            sameTypeIgnoringNullability(source.ksType, target.ksType))
