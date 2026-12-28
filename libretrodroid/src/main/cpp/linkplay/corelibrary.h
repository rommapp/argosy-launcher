#ifndef LIBRETRODROID_CORELIBRARY_H
#define LIBRETRODROID_CORELIBRARY_H

#include <string>

namespace libretrodroid {

/**
 * Loads a copy of the core at [path] with its own globals and with free memory right behind it,
 * where a core can place the code it generates. Throws when the core can't be loaded.
 */
void* loadSeparateCore(const std::string& path);

}

#endif
