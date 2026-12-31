# Rules for R8's pass over the tests themselves.

# An annotation the test libraries bring refers to a class that only Java's compiler has. Nothing
# reads it while the tests run.
-dontwarn javax.lang.model.element.Modifier
