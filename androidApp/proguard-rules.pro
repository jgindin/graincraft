# R8 rules for the release build, beside Android's defaults and the rules the libraries bring.
#
# There are none, because the app finds nothing by name while it runs: its files are read and written
# by serializers that the Kotlin compiler generates, and its screens are ordinary code. Add a rule
# only for something that is looked up by name, and say what looks it up.
