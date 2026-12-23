package com.searchbrowser.android.engine

import org.json.JSONObject

/**
 * Injected JavaScript modules for Search's signature features:
 * 1. Persistent Element Zapper ("Hide anything, for good")
 * 2. Distraction-free Reading Mode
 */
object WebScripts {

    fun buildHideCssScript(selectors: List<String>): String {
        if (selectors.isEmpty()) {
            return """
                (function() {
                    var el = document.getElementById('__search_zapper_style__');
                    if (el) el.remove();
                })();
            """.trimIndent()
        }
        val css = selectors.joinToString("\n") { "$it { display: none !important; visibility: hidden !important; }" }
        val escapedCss = JSONObject.quote(css)
        return """
            (function() {
                var css = $escapedCss;
                var style = document.getElementById('__search_zapper_style__');
                if (!style) {
                    style = document.createElement('style');
                    style.id = '__search_zapper_style__';
                    (document.head || document.documentElement).appendChild(style);
                }
                style.textContent = css;
            })();
        """.trimIndent()
    }

    const val ACTIVATE_ZAPPER_JS: String = """
        (function() {
            if (window.__searchZapperActive) return;
            window.__searchZapperActive = true;

            var overlay = document.createElement('div');
            overlay.id = '__search_zapper_highlight__';
            overlay.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483647;border:2px solid #EF4444;background:rgba(239,68,68,0.16);border-radius:6px;transition:all 80ms ease;display:none;';
            document.documentElement.appendChild(overlay);

            function cssEscape(str) {
                return (window.CSS && CSS.escape) ? CSS.escape(str) : str.replace(/([^\w-])/g, '\\$1');
            }

            function buildSelector(el) {
                if (!el || el.nodeType !== 1) return '';
                if (el.id) return '#' + cssEscape(el.id);

                var parts = [];
                var cur = el;
                var depth = 0;
                while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && depth < 5) {
                    var tag = cur.tagName.toLowerCase();
                    if (cur.id) {
                        parts.unshift('#' + cssEscape(cur.id));
                        break;
                    }
                    var classes = Array.from(cur.classList || [])
                        .filter(function(c) { return c.length > 1 && c.length < 40 && !/^\d/.test(c); })
                        .slice(0, 2);
                    var seg = tag;
                    if (classes.length > 0) {
                        seg += '.' + classes.map(cssEscape).join('.');
                    } else if (cur.parentElement) {
                        var siblings = Array.from(cur.parentElement.children).filter(function(s) {
                            return s.tagName === cur.tagName;
                        });
                        if (siblings.length > 1) {
                            seg += ':nth-of-type(' + (siblings.indexOf(cur) + 1) + ')';
                        }
                    }
                    parts.unshift(seg);
                    if (document.querySelectorAll(parts.join(' > ')).length === 1) break;
                    cur = cur.parentElement;
                    depth++;
                }
                return parts.join(' > ');
            }

            window.__searchZapperHighlight = function(e) {
                var target = e.target;
                if (!target || target.id === '__search_zapper_highlight__') return;
                var rect = target.getBoundingClientRect();
                overlay.style.display = 'block';
                overlay.style.left = rect.left + 'px';
                overlay.style.top = rect.top + 'px';
                overlay.style.width = rect.width + 'px';
                overlay.style.height = rect.height + 'px';
            };

            window.__searchZapperClick = function(e) {
                e.preventDefault();
                e.stopPropagation();
                e.stopImmediatePropagation();
                var target = e.target;
                if (!target || target === document.body || target === document.documentElement) return false;
                var selector = buildSelector(target);
                if (selector) {
                    target.style.setProperty('display', 'none', 'important');
                    overlay.style.display = 'none';
                    if (window.SearchAndroidBridge && window.SearchAndroidBridge.onElementZapped) {
                        window.SearchAndroidBridge.onElementZapped(window.location.hostname || '', selector);
                    }
                }
                return false;
            };

            document.addEventListener('pointermove', window.__searchZapperHighlight, true);
            document.addEventListener('touchstart', window.__searchZapperHighlight, { capture: true, passive: true });
            document.addEventListener('click', window.__searchZapperClick, true);
        })();
    """

    const val DEACTIVATE_ZAPPER_JS: String = """
        (function() {
            window.__searchZapperActive = false;
            if (window.__searchZapperHighlight) {
                document.removeEventListener('pointermove', window.__searchZapperHighlight, true);
                document.removeEventListener('touchstart', window.__searchZapperHighlight, true);
            }
            if (window.__searchZapperClick) {
                document.removeEventListener('click', window.__searchZapperClick, true);
            }
            var overlay = document.getElementById('__search_zapper_highlight__');
            if (overlay) overlay.remove();
        })();
    """

    fun buildReaderModeScript(enable: Boolean, isDark: Boolean): String {
        if (!enable) {
            return """
                (function() {
                    var reader = document.getElementById('__search_reader_overlay__');
                    if (reader) reader.remove();
                    document.documentElement.style.overflow = '';
                    document.body.style.overflow = '';
                })();
            """.trimIndent()
        }
        val bg = if (isDark) "#111113" else "#FAF9F6"
        val fg = if (isDark) "#E8E8EC" else "#1A1A1C"
        val muted = if (isDark) "#9A9AA3" else "#666670"
        val border = if (isDark) "#27272A" else "#E4E4E7"

        return """
            (function() {
                var existing = document.getElementById('__search_reader_overlay__');
                if (existing) existing.remove();

                var title = (document.querySelector('h1') && document.querySelector('h1').innerText.trim()) || document.title || '';
                var candidates = Array.from(document.querySelectorAll('article, main, [role="main"], .post-content, .article-body, .entry-content'));
                var best = null;
                var bestScore = 0;

                candidates.forEach(function(el) {
                    var textLen = (el.innerText || '').trim().length;
                    if (textLen > bestScore) {
                        bestScore = textLen;
                        best = el;
                    }
                });

                var paragraphs = [];
                if (best && bestScore > 250) {
                    paragraphs = Array.from(best.querySelectorAll('h2, h3, p, blockquote, pre, ul, ol'));
                } else {
                    paragraphs = Array.from(document.querySelectorAll('p')).filter(function(p) {
                        return (p.innerText || '').trim().length > 40;
                    });
                }

                var htmlParts = [];
                paragraphs.forEach(function(node) {
                    var txt = (node.innerText || '').trim();
                    if (!txt) return;
                    var tag = node.tagName.toLowerCase();
                    if (tag === 'h2' || tag === 'h3' || tag === 'blockquote' || tag === 'pre') {
                        htmlParts.push('<' + tag + '>' + node.innerText.replace(/</g, '&lt;') + '</' + tag + '>');
                    } else if (tag === 'ul' || tag === 'ol') {
                        var items = Array.from(node.querySelectorAll('li')).map(function(li) {
                            return '<li>' + li.innerText.replace(/</g, '&lt;') + '</li>';
                        }).join('');
                        if (items) htmlParts.push('<' + tag + '>' + items + '</' + tag + '>');
                    } else {
                        htmlParts.push('<p>' + txt.replace(/</g, '&lt;') + '</p>');
                    }
                });

                if (htmlParts.length === 0) {
                    htmlParts.push('<p>' + (document.body.innerText || 'No readable article text found on this page.').slice(0, 6000).replace(/</g, '&lt;').replace(/\n+/g, '</p><p>') + '</p>');
                }

                var overlay = document.createElement('div');
                overlay.id = '__search_reader_overlay__';
                overlay.style.cssText = 'position:fixed;inset:0;z-index:2147483646;overflow-y:auto;-webkit-overflow-scrolling:touch;background:$bg;color:$fg;padding:56px 22px 120px 22px;font-family:Georgia,serif;';

                overlay.innerHTML = '<div style="max-width:660px;margin:0 auto;">'
                    + '<div style="font-family:system-ui,sans-serif;font-size:12px;letter-spacing:0.06em;text-transform:uppercase;color:$muted;margin-bottom:10px;">' + (window.location.hostname || '') + ' · Reading Mode</div>'
                    + '<h1 style="font-size:28px;line-height:1.25;margin:0 0 22px 0;font-weight:700;color:$fg;">' + title.replace(/</g, '&lt;') + '</h1>'
                    + '<hr style="border:none;border-top:1px solid $border;margin:0 0 24px 0;" />'
                    + '<div style="font-size:19px;line-height:1.72;">' + htmlParts.join('') + '</div>'
                    + '</div>';

                document.documentElement.appendChild(overlay);
                document.documentElement.style.overflow = 'hidden';
                document.body.style.overflow = 'hidden';
            })();
        """.trimIndent()
    }
}
