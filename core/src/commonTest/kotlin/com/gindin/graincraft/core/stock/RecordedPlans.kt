package com.gindin.graincraft.core.stock

/**
 * What the plans of [RealDesigns] from [RealRacks] score, which [RealDesignsTest] holds them to. A
 * plan that has become better fails it too, so that the table stays true. To write it again, for a
 * change that is meant to change plans:
 *
 * `RECORD_PLANS=1 ./gradlew :core:jvmTest --tests '*RecordPlansTest' --rerun`
 *
 * Then look at the difference: no row may have become worse, by the first column that differs,
 * without a reason to give for it. Less is better in every column but the last.
 */
internal val RECORDED_PLANS =
  """
design                                                  rack   unplaced in3 used pieces   long   wide crosscuts replaned settings left in3 best
edge stripes 18x12                                      enough        0   630.56      4  84.75  18.06         4        0        4     0.00 yes
edge stripes 18x12                                      short         5   228.44      2  43.00   8.50         2        0        2     0.00 yes
edge stripes 18x12                                      mixed         0   572.81      3 156.00  20.38         3        2        4   741.91 yes
edge stripes 18x12                                      large         0   547.24      4 248.50  20.25         4        2        6  1399.41 yes
edge stripes 16x10                                      enough        0   455.00      4  75.25  12.19         4        0        4     0.00 yes
edge stripes 16x10                                      short         5   174.41      2  38.75   4.50         2        0        2     0.00 yes
edge stripes 16x10                                      mixed         0   415.65      2 142.00  14.00         2        3        4  1317.69 yes
edge stripes 16x10                                      large         0   340.56      4 150.13  15.88         4        2        6   254.72 yes
edge stripes 24x16                                      enough        0  1233.16      3 133.75  17.63         5        1        4     0.00 yes
edge stripes 24x16                                      short        10   378.19      2  54.50   9.25         2        0        2     0.00 yes
edge stripes 24x16                                      mixed         0  1702.43      5 264.63  28.00         6        2        7   822.88 yes
edge stripes 24x16                                      large         0  1096.09      5 264.88  24.13         6        2        7   916.90 yes
end stripes 18x12                                       enough        0   685.27      4  95.25  14.47         4        0        4     0.00 yes
end stripes 18x12                                       short         5   204.20      2  48.75   5.53         2        0        2    34.59 yes
end stripes 18x12                                       mixed         0   644.87      3 201.00  19.13         3        2        5  1245.19 yes
end stripes 18x12                                       large         0   606.44      2 223.00  14.88         2        2        3  1355.16 yes
end stripes 16x10                                       enough        0   503.96      4  77.25  13.14         4        0        4     0.00 yes
end stripes 16x10                                       short         5   195.17      2  39.75   4.91         2        0        2     0.00 yes
end stripes 16x10                                       mixed         0   469.32      2 142.00  14.00         2        0        2  1310.44 yes
end stripes 16x10                                       large         0   381.30      4 137.63  16.25         4        1        5   250.59 yes
end stripes 24x16                                       enough        0  1345.13      4 173.38  16.84         5        0        4   127.83 yes
end stripes 24x16                                       short         5   433.89      2  70.75   6.72         2        0        2    41.50 yes
end stripes 24x16                                       mixed         0  1318.14      2 159.00  15.25         3        0        2   590.88 yes
end stripes 24x16                                       large         0  1167.66      3 257.75  20.25         3        0        3  1192.91 yes
end checkerboard 18x12                                  enough        0   745.00      4  95.75  15.50         4        0        4     0.00 yes
end checkerboard 18x12                                  short         6   207.94      2  47.50   4.38         2        0        2     0.00 yes
end checkerboard 18x12                                  mixed         0   660.93      2 159.00  15.25         2        3        3  1245.19 yes
end checkerboard 18x12                                  large         0   651.65      3 155.25  15.50         3        3        4   769.78 yes
end checkerboard 16x10                                  enough        0   488.52      5  89.00  13.63         5        0        5     0.00 yes
end checkerboard 16x10                                  short         3   232.06      3  52.50   6.63         3        0        3     0.00 yes
end checkerboard 16x10                                  mixed         0   406.01      2 142.00  14.00         2        0        2  1332.19 yes
end checkerboard 16x10                                  large         0   405.40      2 153.00  13.88         2        0        2  1443.66 yes
end checkerboard 24x16                                  enough        0  1398.63      4 134.00  20.88         4        0        4     0.00 yes
end checkerboard 24x16                                  short         8   356.78      2  67.00   5.33         2        0        2     0.00 yes
end checkerboard 24x16                                  mixed         0  1292.52      3 192.00  22.00         4        1        4   648.88 yes
end checkerboard 24x16                                  large         0  1164.97      5 293.38  24.75         5        2        6  1222.41 yes
end brick 18x12                                         enough        0  1093.74      4 116.25  25.75         6        0        4   111.76 yes
end brick 18x12                                         short         6   219.88      2  37.75  10.13         2        0        2     0.00 yes
end brick 18x12                                         mixed         5   454.47      2  79.00  11.50         3        0        2   180.56 yes
end brick 18x12                                         large         0  1219.00      5 298.25  32.38         6        0        5  1044.78 yes
end brick 16x10                                         enough        0   874.50      4  92.75  25.75         6        0        4    87.78 yes
end brick 16x10                                         short         6   174.47      2  30.00  10.13         2        0        2     0.00 yes
end brick 16x10                                         mixed         5   313.44      2  79.00  11.50         3        0        2   234.56 yes
end brick 16x10                                         large         0   981.05      4 251.00  25.25         6        0        4   888.61 yes
end brick 24x16                                         enough        0  2424.29      4 211.38  29.13         7        0        4   167.98 yes
end brick 24x16                                         short         5  1037.34      2  92.63  10.00         3        0        2     0.00 yes
end brick 24x16                                         mixed         8   449.60      2  96.00  12.75         2        0        2   318.00 yes
end brick 24x16                                         large         2  1601.85      4 222.75  23.25         5        0        4   364.31 yes
end basketweave 18x12                                   enough        0  1000.34      2  70.63  14.13         3        0        2     0.00 yes
end basketweave 18x12                                   short        25   165.38      1  24.50   3.38         1        0        1     0.00 yes
end basketweave 18x12                                   mixed         0   986.72      2 159.00  15.25         3        0        2   909.88 yes
end basketweave 18x12                                   large         0   935.52      4 270.63  23.38         4        0        4  1355.16 yes
end basketweave 16x10                                   enough        0   737.02      5  96.00  19.72         5        0        5    24.13 yes
end basketweave 16x10                                   short        16   307.19      3  56.75   8.15         3        0        3     0.00 yes
end basketweave 16x10                                   mixed         0   702.90      2 142.00  14.00         3        0        2  1040.38 yes
end basketweave 16x10                                   large         0   589.45      5 173.00  19.75         5        0        5   250.59 yes
end basketweave 24x16                                   enough        0  1836.63      4 172.88  25.00         5        0        4   305.47 yes
end basketweave 24x16                                   short        22   686.44      2  68.75  10.00         2        0        2     0.00 yes
end basketweave 24x16                                   mixed         0  1801.36      3 201.00  19.13         4        0        3   590.88 yes
end basketweave 24x16                                   large         0  1591.74      4 270.75  24.25         4        0        4  1108.13 yes
end pixel grid 18x12                                    enough        0  1575.39     15 229.88  81.50        18        0       15    11.16 yes
end pixel grid 18x12                                    short         3  1262.39     13 191.75  67.75        15        0       13     0.00 yes
end pixel grid 18x12                                    mixed         0  2001.33      4 177.75  28.88        12        1        5   248.32 yes
end pixel grid 18x12                                    large         0  1348.67      8 403.75  42.75        17        0        6   561.19 yes
end pixel grid 16x10                                    enough        0  1331.09     17 218.00  82.10        17        0       17     0.00 yes
end pixel grid 16x10                                    short         2   984.13     15 192.50  60.35        15        0       15     0.00 yes
end pixel grid 16x10                                    mixed         2  1141.81      3 164.00  24.50         7        2        4   543.87 yes
end pixel grid 16x10                                    large         2   818.35      8 363.50  43.25        11        2       10   898.44 yes
end pixel grid 24x16                                    enough        0  3281.58     22 281.75 128.25        22        0       22     0.00 yes
end pixel grid 24x16                                    short         2  2819.96     20 255.75 110.50        20        0       20     0.00 yes
end pixel grid 24x16                                    mixed         4  2311.14      4 205.75  26.38        13        1        5   525.63 yes
end pixel grid 24x16                                    large         0  2889.26     11 622.13  65.75        18        0       11  1517.41 yes
end chaotic 18x12                                       enough        0   961.83     10 240.50  20.50        10        0       10    26.95 yes
end chaotic 18x12                                       short         3   758.78      9 215.00  15.88         9        0        9     0.00 yes
end chaotic 18x12                                       mixed         0   808.20      3 205.00  20.00         3        0        3  1245.19 yes
end chaotic 18x12                                       large         0   696.59      7 229.13  25.75         7        0        6   296.44 yes
end chaotic 16x10                                       enough        0   664.00      8 157.00  16.88         8        0        8     0.00 yes
end chaotic 16x10                                       short         3   467.88      7 135.50  12.06         7        0        7     0.00 yes
end chaotic 16x10                                       mixed         0   569.00      4 190.63  23.38         4        3        6   760.20 yes
end chaotic 16x10                                       large         0   445.63      5 158.63  15.50         5        0        5   140.84 yes
end chaotic 24x16                                       enough        0  1723.59     14 485.75  24.81        14        0       14     0.00 yes
end chaotic 24x16                                       short         3  1388.19     12 416.25  20.00        12        0       12     0.00 yes
end chaotic 24x16                                       mixed         0  1665.74      5 310.00  28.50         5        2        7  1085.69 yes
end chaotic 24x16                                       large         0  1362.67      7 293.75  29.50         7        2        8   202.94 yes
end chevron 18x12                                       enough        0  1084.90      2 130.50  15.13         4        0        2    80.75 yes
end chevron 18x12                                       short        40     0.00      0   0.00   0.00         0        0        0     0.00 yes
end chevron 18x12                                       mixed         0  1338.13      4 291.25  26.25         6        0        4   595.66 yes
end chevron 18x12                                       large         0  1032.62      4 253.75  19.88         5        0        4   300.98 yes
end chevron 16x10                                       enough        0   727.95      4 103.75  24.13         4        0        4    32.87 yes
end chevron 16x10                                       short        21   281.72      2  51.50   8.75         2        0        2     0.00 yes
end chevron 16x10                                       mixed         0   882.51      3 256.00  20.88         5        0        3   684.02 yes
end chevron 16x10                                       large         0   691.27      4 265.38  22.75         4        0        4   460.33 yes
end chevron 24x16                                       enough        0  1992.77      3 270.13  22.38         6        0        3   289.60 yes
end chevron 24x16                                       short        40   436.05      1  45.75   7.63         1        0        1     0.00 yes
end chevron 24x16                                       mixed         2  2637.99      4 358.00  32.25         5        0        4   933.44 yes
end chevron 24x16                                       large         0  1903.27      6 537.00  36.88         6        0        6   433.30 yes
end tumbling cubes 18x12                                enough        0  1217.33      3  93.38  29.41         4        0        3    78.43 yes
end tumbling cubes 18x12                                short        19     0.00      0   0.00   0.00         0        0        0     0.00 yes
end tumbling cubes 18x12                                mixed         2   608.66      3 203.25  20.63         3        0        3   687.84 yes
end tumbling cubes 18x12                                large         2   531.88      2 164.00  11.50         2        0        2  1355.16 yes
end tumbling cubes 16x10                                enough        0   932.12      3  77.63  28.28         4        0        3   127.29 yes
end tumbling cubes 16x10                                short        17     0.00      0   0.00   0.00         0        0        0     0.00 yes
end tumbling cubes 16x10                                mixed         1   612.59      3 166.25  23.13         3        0        3   760.20 yes
end tumbling cubes 16x10                                large         0   882.36      4 298.00  29.88         4        0        4  1467.98 yes
end tumbling cubes 24x16                                enough        0  2344.29      4 175.13  36.64         5        0        4     0.00 yes
end tumbling cubes 24x16                                short        22    99.14      1  35.25   1.41         1        0        1     0.00 yes
end tumbling cubes 24x16                                mixed         2  1210.79      2 168.00  15.25         4        0        2   254.00 yes
end tumbling cubes 24x16                                large         2   978.24      2 187.00  15.25         2        0        2  1192.91 yes
face stripes 18x11                                      enough        0   294.46      4  83.25  14.25         4        0        4     0.00 yes
face stripes 18x11                                      short         5   111.89      2  42.75   5.23         2        0        2     0.00 yes
face stripes 18x11                                      mixed         0   267.60      3 129.25  13.00         3        0        3   178.61 yes
face stripes 18x11                                      large         0   268.61      2 173.00  16.38         2        0        2   903.55 yes
face stripes 16x10                                      enough        0   235.82      4  75.25  13.25         4        0        4    11.65 yes
face stripes 16x10                                      short         5    85.54      2  38.75   5.02         2        0        2    11.65 yes
face stripes 16x10                                      mixed         0   223.99      2  72.25   9.13         3        0        2    80.54 yes
face stripes 16x10                                      large         0   219.76      2  96.00  13.63         2        0        2   275.91 yes
face stripes 12x8                                       enough        0   157.94      4  59.25  11.25         4        0        4     7.37 yes
face stripes 12x8                                       short         5    60.63      2  30.75   4.42         2        0        2     7.37 yes
face stripes 12x8                                       mixed         0   152.26      3  89.25  12.50         3        0        3    99.35 yes
face stripes 12x8                                       large         0   114.69      3  72.63  10.50         4        0        2    28.26 yes
face bookmatch 18x11                                    enough        0   243.00      1  20.25   6.00         1        0        1     0.00 yes
face bookmatch 18x11                                    short         1     0.00      0   0.00   0.00         0        0        0     0.00 yes
face bookmatch 18x11                                    mixed         0   248.06      1 109.00   7.25         1        0        1  1288.69 yes
face bookmatch 18x11                                    large         0   248.06      1  41.00   7.25         1        0        1   302.69 yes
face bookmatch 16x10                                    enough        0   200.75      1  18.25   5.50         1        0        1     0.00 yes
face bookmatch 16x10                                    short         1     0.00      0   0.00   0.00         0        0        0     0.00 yes
face bookmatch 16x10                                    mixed         0   207.69      1 109.00   7.25         1        0        1  1317.69 yes
face bookmatch 16x10                                    large         0   204.13      1  38.00   6.50         1        0        1   258.38 yes
face bookmatch 12x8                                     enough        0   128.25      1  14.25   4.50         1        0        1     0.00 yes
face bookmatch 12x8                                     short         1     0.00      0   0.00   0.00         0        0        0     0.00 yes
face bookmatch 12x8                                     mixed         0   147.06      1 109.00   7.25         1        0        1  1375.69 yes
face bookmatch 12x8                                     large         0    99.75      1  34.75   5.38         1        0        1   180.15 yes
end checkerboard, small                                 enough        0   232.91      4  51.75   9.00         4        0        4     0.00 yes
end checkerboard, small                                 short         2   114.28      2  25.75   4.44         2        0        2     0.00 yes
end checkerboard, small                                 mixed         0   178.52      2  55.75   8.25         2        1        3   231.53 yes
end checkerboard, small                                 large         0   154.04      3 117.50  12.13         3        1        2   304.22 yes
edge stripes, small                                     enough        0   137.97      4  51.25   8.69         4        0        4     0.00 yes
edge stripes, small                                     short         5    58.54      2  26.75   3.50         2        0        2     0.00 yes
edge stripes, small                                     mixed         0    89.33      2  92.25   9.25         2        3        4   217.36 yes
edge stripes, small                                     large         0    94.43      2  72.75   7.38         2        3        4   126.83 yes
face bookmatch, small                                   enough        0    64.31      1  12.25   3.50         1        0        1     0.00 yes
face bookmatch, small                                   short         1     0.00      0   0.00   0.00         0        0        0     0.00 yes
face bookmatch, small                                   mixed         0    93.97      1  42.00   3.88         1        0        1   231.53 yes
face bookmatch, small                                   large         0    68.84      1  55.00   5.13         1        0        1   329.60 yes
edge stripes, large                                     enough        0  1996.67      7 273.25  28.13         7        0        4    59.75 yes
edge stripes, large                                     short         5  1229.82      5 195.00  18.31         5        0        2    59.75 yes
edge stripes, large                                     mixed         6  1287.80      2 159.00  15.25         2        3        4  1027.69 yes
edge stripes, large                                     large         4  1387.44      3 203.00  21.50         3        5        5   672.28 yes
end brick, large                                        enough        0  3439.69      6 319.50  44.00         8        0        6     0.00 yes
end brick, large                                        short         7  1484.90      4 158.75  27.92         4        0        4     0.00 yes
end brick, large                                        mixed        10   820.52      2  96.00  12.75         2        0        2   328.38 yes
end brick, large                                        large         1  3673.85      6 400.00  38.50         8        0        6   249.61 yes
end chevron, large                                      enough        0  3069.61      4 344.25  29.50         6        0        4   112.81 yes
end chevron, large                                      short        43  1057.91      2 115.75  14.63         2        0        2     0.00 yes
end chevron, large                                      mixed        21  2646.11      4 365.00  28.13         5        0        4   757.63 yes
end chevron, large                                      large         0  3104.27      6 527.00  44.00         6        0        6   509.20 yes
edge stripes, narrow                                    enough        0   422.76      4 155.25  10.44         4        0        4     0.00 yes
edge stripes, narrow                                    short         5   176.53      2  78.75   4.00         2        0        2     0.00 yes
edge stripes, narrow                                    mixed         0   494.87      2 199.00  17.00         2        3        4   579.09 yes
edge stripes, narrow                                    large         0   430.99      2 138.00  12.75         2        3        4   306.56 yes
end tumbling cubes, narrow                              enough        0  1002.20      4 107.75  24.58         4        0        4     0.00 yes
end tumbling cubes, narrow                              short        12    69.19      1  27.00   1.28         1        0        1     0.00 yes
end tumbling cubes, narrow                              mixed         1   691.16      2 131.00  17.75         2        0        2   668.79 yes
end tumbling cubes, narrow                              large         0   924.07      3 310.00  26.13         3        0        3  1310.91 yes
end checkerboard, metric                                enough        0   707.53      4  92.04  15.31         4        0        4     0.00 yes
end checkerboard, metric                                short         6   197.67      2  45.65   4.33         2        0        2     0.00 yes
end checkerboard, metric                                mixed         0   631.72      2 159.00  15.25         2        3        3  1258.63 yes
end checkerboard, metric                                large         0   568.49      3 129.63  17.13         3        3        4   784.38 yes
edge stripes, metric                                    enough        0   477.27      4  82.12  11.71         4        0        4     0.00 yes
edge stripes, metric                                    short         5   184.04      2  42.18   4.36         2        0        2     0.00 yes
edge stripes, metric                                    mixed         0   429.84      2 142.00  14.00         2        3        4  1292.80 yes
edge stripes, metric                                    large         0   396.94      3 146.63  11.50         3        1        4   324.35 yes
end chaotic, metric                                     enough        0   596.13      8 142.21  16.72         8        0        8     0.00 yes
end chaotic, metric                                     short         3   417.80      7 122.56  11.91         7        0        7     0.00 yes
end chaotic, metric                                     mixed         0   508.85      3 188.00  18.75         3        0        3  1337.24 yes
end chaotic, metric                                     large         0   430.12      5 199.00  18.63         5        1        6   350.40 yes
face stripes, metric                                    enough        0   259.00      4  77.39  13.49         4        0        4     0.00 yes
face stripes, metric                                    short         5    99.91      2  39.82   5.02         2        0        2     0.00 yes
face stripes, metric                                    mixed         0   248.13      3 129.25  13.00         3        0        3   185.71 yes
face stripes, metric                                    large         0   228.43      2  96.00  13.63         2        0        2   272.29 yes
edge fibonacci stripes                                  enough        0   575.73      5 105.00  20.38         5        0        5     0.00 yes
edge fibonacci stripes                                  short         6   262.61      3  63.25  10.63         3        0        3     0.00 yes
edge fibonacci stripes                                  mixed         0   649.24      4 214.25  23.13         4        2        5  1288.69 yes
edge fibonacci stripes                                  large         0   485.85      5 212.38  21.63         5        0        5   496.70 yes
edge pinstripes                                         enough        0   545.89      3  82.88  19.00         4        2        4    43.83 yes
edge pinstripes                                         short        10   167.34      1  21.00   6.38         1        0        1     0.00 yes
edge pinstripes                                         mixed         0   529.42      3 256.00  20.88         4        4        5   741.91 yes
edge pinstripes                                         large         0   501.08      4 189.50  21.75         4        1        5   487.44 yes
edge mirrored stripes of four woods                     enough        0   434.41      4  83.50  15.19         4        0        4     0.00 yes
edge mirrored stripes of four woods                     short         9     0.00      0   0.00   0.00         0        0        0     0.00 yes
edge mirrored stripes of four woods                     mixed         0   626.59      4 160.00  22.88         5        0        4   245.81 yes
edge mirrored stripes of four woods                     large         0   416.41      5 169.00  19.50         5        0        5   195.23 yes
edge cherry in a walnut border                          enough        0   491.63      3  63.00  13.38         3        0        3     0.00 yes
edge cherry in a walnut border                          short         8     0.00      0   0.00   0.00         0        0        0     0.00 yes
edge cherry in a walnut border                          mixed         0   543.24      3 123.25  14.00         4        0        3   169.53 yes
edge cherry in a walnut border                          large         0   415.38      3 117.88  14.50         3        0        2   462.00 yes
edge 15 thin stripes                                    enough        0   551.47      3 104.25  16.75         5        0        3    29.06 yes
edge 15 thin stripes                                    short        13   100.78      1  21.50   3.75         1        0        1     0.00 yes
edge 15 thin stripes                                    mixed         0   480.34      4 300.25  27.25         4        0        4   788.75 yes
edge 15 thin stripes                                    large         0   483.07      5 222.13  24.50         5        0        5   625.95 yes
edge 12 widths of two woods                             enough        0   731.06     11 231.75  25.94        11        0       11     0.00 yes
edge 12 widths of two woods                             short         3   539.75      9 189.25  20.13         9        0        9     0.00 yes
edge 12 widths of two woods                             mixed         0   646.72      5 271.25  27.00         5        7       10  1288.69 yes
edge 12 widths of two woods                             large         0   542.97      7 219.75  25.38         7        5        9   238.22 yes
edge 12 widths of walnut                                enough        0   727.76     11 250.00  24.06        11        0       11     0.00 yes
edge 12 widths of walnut                                short         2   627.13     10 227.00  20.56        10        0       10     0.00 yes
edge 12 widths of walnut                                mixed         0   663.81      4 284.00  24.63         4        9       11  1259.69 yes
edge 12 widths of walnut                                large         0   511.72      5 189.88  25.38         5        6        9   469.00 yes
edge 16 widths of walnut                                enough        0   987.02     15 373.25  31.50        15        0       15     0.00 yes
edge 16 widths of walnut                                short         1   876.55     14 348.00  29.31        14        0       14     0.00 yes
edge 16 widths of walnut                                mixed         0   895.12      3 220.63  19.13         4       12       14  1230.69 yes
edge 16 widths of walnut                                large         0   735.37      6 261.00  29.38         6        9       12   865.05 no
end stripes of 10 widths                                enough        0   669.22      9 189.50  16.56         9        0        9    31.25 yes
end stripes of 10 widths                                short         4   366.75      6 124.50   9.56         6        0        6    31.25 yes
end stripes of 10 widths                                mixed         0   627.36      4 145.00  22.88         4        1        5   245.81 yes
end stripes of 10 widths                                large         0   460.17      5 180.00  19.88         5        3        4   195.23 yes
end checkerboard of 1" cells                            enough        0   698.53      4 137.00  15.63         4        0        4     0.00 yes
end checkerboard of 1" cells                            short        10   173.77      2  68.50   3.38         2        0        2     0.00 yes
end checkerboard of 1" cells                            mixed         0   819.04      2 131.00  17.75         2        5        3   577.38 yes
end checkerboard of 1" cells                            large         0   615.45      4 250.75  18.75         4        1        4   494.82 yes
end checkerboard 2-1/2" thick                           enough        0   805.59      4 110.00  15.13         4        0        0    46.81 yes
end checkerboard 2-1/2" thick                           short         4   296.90      2  54.50   5.13         2        0        0     0.00 yes
end checkerboard 2-1/2" thick                           mixed         6     0.00      0   0.00   0.00         0        0        0     0.00 yes
end checkerboard 2-1/2" thick                           large         6     0.00      0   0.00   0.00         0        0        0     0.00 yes
end brick of walnut and padauk                          enough        0  1037.12      3  88.00  22.40         5        0        2   191.80 yes
end brick of walnut and padauk                          short         6   120.53      1  18.25   6.60         1        0        1     0.00 yes
end brick of walnut and padauk                          mixed         4   606.22      1  78.00  10.00         3        0        2   348.44 yes
end brick of walnut and padauk                          large         4   532.05      2 163.00  15.38         3        0        2   795.98 yes
end basketweave of five strips                          enough        0  1744.05      9 273.00  56.63        15        1       10    22.06 yes
end basketweave of five strips                          short        22   796.76      6 129.13  35.94         7        0        6     0.00 yes
end basketweave of five strips                          mixed         0  1922.16      7 404.63  38.75        15        0        8   632.50 yes
end basketweave of five strips                          large         0  1706.22     10 503.75  64.00        14        0       11   510.72 yes
end pixel heart                                         enough        0  1401.34     11 191.50  49.68        15        0       11     0.00 yes
end pixel heart                                         short         6   708.00      8 103.25  36.63         8        0        8    21.97 yes
end pixel heart                                         mixed         6  1118.97      4 119.75  21.63         7        1        5   281.81 yes
end pixel heart                                         large         0  1223.80      7 413.25  43.13        13        0        7   839.37 yes
end pixel initials                                      enough        0  1662.40     16 276.38  85.04        21        0       16     9.79 no
end pixel initials                                      short         6  1238.89     15 222.00  73.68        17        0       15     9.79 no
end pixel initials                                      mixed         0  1711.08      9 447.00  48.88        18        1       10   691.64 no
end pixel initials                                      large         0  1613.62     17 577.25  91.63        21        5       19   329.60 no
end chaotic of four woods                               enough        0  1012.02     12 288.50  22.31        12        0       12    33.69 yes
end chaotic of four woods                               short         4   627.64      8 191.75  13.63         8        0        8    26.95 yes
end chaotic of four woods                               mixed         2   705.32      4 175.00  20.38         4        0        4   430.00 yes
end chaotic of four woods                               large         0   738.09      6 191.00  25.63         6        3        7   302.81 yes
end chaotic of two woods, reshuffled                    enough        0   839.72      9 216.00  17.50         9        0        9     0.00 yes
end chaotic of two woods, reshuffled                    short         1   779.30      9 216.25  16.88         9        0        9    31.45 yes
end chaotic of two woods, reshuffled                    mixed         0   876.20      2 159.00  15.25         3        4        3  1245.19 yes
end chaotic of two woods, reshuffled                    large         0   688.44      6 303.63  25.50         6        4        5  1355.16 yes
end chevron of three woods at 30°                       enough        0  2095.26      7 289.38  52.90        15        0        7    29.23 yes
end chevron of three woods at 30°                       short        22   894.78      4 116.75  30.36         6        0        4     0.00 yes
end chevron of three woods at 30°                       mixed         0  2095.06      7 400.38  40.00        14        0        7   420.00 yes
end chevron of three woods at 30°                       large         0  1882.61      7 388.50  41.50        14        0        7   548.63 yes
end cubes of 1-1/2" edges                               enough        0  1339.13      6 151.63  47.21         9        0        6     0.00 yes
end cubes of 1-1/2" edges                               short         8   362.76      3  67.13  15.49         4        0        3     0.00 yes
end cubes of 1-1/2" edges                               mixed         2   613.22      3 173.25  15.50         7        0        3   387.88 yes
end cubes of 1-1/2" edges                               large         2   636.66      5 260.25  31.38         7        0        5   536.53 yes
end checkerboard made from stripes                      enough        0   745.00      4  95.75  15.50         4        0        4     0.00 yes
end checkerboard made from stripes                      short         6   207.94      2  47.50   4.38         2        0        2     0.00 yes
end checkerboard made from stripes                      mixed         2   510.08      2 155.00  12.00         2        0        2  1245.19 yes
end checkerboard made from stripes                      large         0   652.76      3 132.25  15.63         3        3        4   414.00 yes
face bookmatch with a padauk seam                       enough        0   289.50      2  42.50   7.63         2        0        2     0.00 yes
face bookmatch with a padauk seam                       short         2     0.00      0   0.00   0.00         0        0        0     0.00 yes
face bookmatch with a padauk seam                       mixed         1    88.59      1  23.00   2.50         1        0        1    26.41 yes
face bookmatch with a padauk seam                       large         0   278.78      2  75.75   9.25         2        0        2   462.00 yes
end checkerboard 18x12, thin kerf                       enough        0   727.44      4  94.25  15.38         4        0        4     0.00 yes
end checkerboard 18x12, thin kerf                       short         6   204.66      2  46.75   4.38         2        0        2     0.00 yes
end checkerboard 18x12, thin kerf                       mixed         0   644.67      2 159.00  15.25         2        3        3  1251.08 yes
end checkerboard 18x12, thin kerf                       large         0   575.06      3 129.63  17.13         3        3        3   776.18 yes
end basketweave 16x10, drum sander                      enough        0   698.09      4  74.00  18.73         4        0        4     0.00 yes
end basketweave 16x10, drum sander                      short        17   275.61      3  54.69   7.60         3        0        3     0.00 yes
end basketweave 16x10, drum sander                      mixed         0   680.36      2 142.00  14.00         3        0        2  1060.31 yes
end basketweave 16x10, drum sander                      large         0   578.91      5 173.00  19.75         5        0        5   256.27 yes
edge stripes 24x16, no planer                           enough        0  1233.16      3 133.75  17.63         5        1        4     0.00 yes
edge stripes 24x16, no planer                           short        10   378.19      2  54.50   9.25         2        0        2     0.00 yes
edge stripes 24x16, no planer                           mixed         0  1702.43      5 264.63  28.00         6        2        7   822.88 yes
edge stripes 24x16, no planer                           large         0  1096.09      5 264.88  24.13         6        2        7   916.90 yes
edge 12 widths of two woods, wide kerf and wavy edges   enough        0   810.45     11 231.75  28.75        11        0       11     0.00 yes
edge 12 widths of two woods, wide kerf and wavy edges   short         3   601.01      9 189.25  22.41         9        0        9     0.00 yes
edge 12 widths of two woods, wide kerf and wavy edges   mixed         0   685.20      5 271.25  27.00         5        7       10  1288.23 yes
edge 12 widths of two woods, wide kerf and wavy edges   large         0   567.47      6 187.38  25.13         6        5        8   237.96 yes
edge stripes, metric, metric                            enough        0   473.45      4  81.99  11.63         4        0        4     0.00 yes
edge stripes, metric, metric                            short         5   182.61      2  42.12   4.33         2        0        2     0.00 yes
edge stripes, metric, metric                            mixed         0   426.51      2 142.00  14.00         2        3        4  1293.35 yes
edge stripes, metric, metric                            large         0   395.73      3 146.63  11.50         3        1        4   324.67 yes
"""
    .trim()
