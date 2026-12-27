"""Regenerates every art asset, then checks it: python3 tools/art/build.py"""
import sys

import entities
import models
import sounds
import textures
import validate

for step in (textures.walls, textures.floors, textures.materials, textures.props, textures.items,
             entities.main, textures.icon, models.main, sounds.main):
    step()
sys.exit(validate.main())
