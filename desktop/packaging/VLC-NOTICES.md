# VLC runtime for Symphony Desktop

The Windows and macOS packages include unmodified dynamic libraries and a
selection of audio plugins from VideoLAN's VLC 3.0.24 distribution. Copyright
VideoLAN, the VLC authors and the authors of the included codecs.

LibVLC and libvlccore are available under the GNU LGPL 2.1 or later.
Some plugins and their dependencies use the GNU GPL 2 or later. See the
accompanying LGPL-2.1.txt and GPL-2.txt and the individual source files.

- [Official binaries and corresponding VLC source archive](https://download.videolan.org/pub/videolan/vlc/3.0.24/)
- [Dependency versions, build recipes and patches](https://code.videolan.org/videolan/vlc/-/tree/3.0.24/contrib/src)
- [VideoLAN source archives for dependencies](https://download.videolan.org/pub/contrib/)

The adjacent SHA256SUMS identifies the exact upstream archive. The selection
and packaging script is desktop/packaging/vlc_runtime.py in the Symphony
source tree. Set SYMPHONY_VLC_PATH to another compatible VLC 3 library
directory to replace these libraries at runtime.
