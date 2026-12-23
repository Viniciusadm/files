#pragma once

#include <gdk-pixbuf/gdk-pixbuf.h>
#include <gio/gio.h>

G_BEGIN_DECLS

void     screenshot_share_async  (GdkPixbuf            *screenshot,
                                  GAsyncReadyCallback   callback,
                                  gpointer              user_data);
gboolean screenshot_share_finish (GAsyncResult         *result,
                                  GError              **error);

G_END_DECLS
