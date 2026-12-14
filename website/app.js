(function () {
    const lang = (document.documentElement.lang || 'zh-CN').toLowerCase();
    const isEn = lang.startsWith('en');
    const isTw = lang.startsWith('zh-tw') || lang.includes('hant');
    const label = isEn ? {
        dark: 'Switch to light mode', light: 'Switch to dark mode', shot: 'View screenshot: '
    } : isTw ? {
        dark: '切換到亮色模式', light: '切換到暗色模式', shot: '檢視截圖：'
    } : {
        dark: '切换到亮色模式', light: '切换到暗色模式', shot: '查看截图：'
    };

    const topbar = document.getElementById('topbar');
    if (topbar) {
        const sync = () => {
            topbar.classList.toggle('scrolled', window.scrollY > 8);
        };
        sync();
        window.addEventListener('scroll', sync, { passive: true });
    }

    const root = document.documentElement;
    const themeToggle = document.getElementById('themeToggle');
    const themeMeta = document.querySelector('meta[name="theme-color"]');
    const darkMedia = window.matchMedia('(prefers-color-scheme: dark)');
    const storageKey = 'tcl-theme';
    let savedTheme = null;
    try { savedTheme = localStorage.getItem(storageKey); } catch (error) {}

    const syncTheme = theme => {
        root.dataset.theme = theme;
        if (themeToggle) {
            const dark = theme === 'dark';
            themeToggle.setAttribute('aria-label', dark ? label.dark : label.light);
            themeToggle.setAttribute('aria-pressed', String(dark));
            themeToggle.title = dark ? label.dark : label.light;
        }
        if (themeMeta) themeMeta.content = theme === 'dark' ? '#121410' : '#f3efe5';
    };

    syncTheme(root.dataset.theme || (darkMedia.matches ? 'dark' : 'light'));

    if (themeToggle) {
        themeToggle.addEventListener('click', () => {
            const next = root.dataset.theme === 'dark' ? 'light' : 'dark';
            const apply = () => {
                syncTheme(next);
                savedTheme = next;
                try { localStorage.setItem(storageKey, next); } catch (error) {}
            };

            if (document.startViewTransition && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
                document.startViewTransition(apply);
            } else {
                apply();
            }
        });
    }

    const followSystem = event => {
        if (savedTheme === 'light' || savedTheme === 'dark') return;
        syncTheme(event.matches ? 'dark' : 'light');
    };

    if (darkMedia.addEventListener) {
        darkMedia.addEventListener('change', followSystem);
    } else if (darkMedia.addListener) {
        darkMedia.addListener(followSystem);
    }

    const langMenu = document.getElementById('langMenu');
    if (langMenu) {
        const langButton = langMenu.querySelector('.lang-btn');
        const langPop = langMenu.querySelector('.lang-pop');
        const langLinks = langPop ? [...langPop.querySelectorAll('a.lang-opt')] : [];
        let langOpen = false;

        const setLangOpen = open => {
            langOpen = open;
            langMenu.classList.toggle('is-open', open);
            if (langButton) langButton.setAttribute('aria-expanded', String(open));
        };

        const closeLang = focusButton => {
            if (!langOpen) return;
            setLangOpen(false);
            if (focusButton && langButton) langButton.focus();
        };

        if (langButton) {
            langButton.addEventListener('click', event => {
                event.stopPropagation();
                setLangOpen(!langOpen);
                if (langOpen && langLinks.length) langLinks[0].focus({ preventScroll: true });
            });

            langButton.addEventListener('keydown', event => {
                if (event.key === 'ArrowDown' && !langOpen) {
                    event.preventDefault();
                    setLangOpen(true);
                    if (langLinks.length) langLinks[0].focus({ preventScroll: true });
                }
            });
        }

        if (langPop) {
            langPop.addEventListener('keydown', event => {
                const index = langLinks.indexOf(document.activeElement);
                if (event.key === 'Escape') {
                    event.preventDefault();
                    closeLang(true);
                    return;
                }
                if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
                    event.preventDefault();
                    if (!langLinks.length) return;
                    const step = event.key === 'ArrowDown' ? 1 : -1;
                    const next = index < 0 ? 0 : (index + step + langLinks.length) % langLinks.length;
                    langLinks[next].focus({ preventScroll: true });
                }
                if (event.key === 'Tab') closeLang(false);
            });
        }

        document.addEventListener('click', event => {
            if (!langMenu.contains(event.target)) closeLang(false);
        });

        document.addEventListener('keydown', event => {
            if (event.key === 'Escape') closeLang(true);
        });

        langMenu.addEventListener('focusout', event => {
            if (!langMenu.contains(event.relatedTarget)) closeLang(false);
        });
    }

    const lines = [...document.querySelectorAll('.hero-title .type-line')];
    if (lines.length) {
        const copy = lines.map(line => line.dataset.text || line.textContent);
        const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

        if (reduced) {
            lines.forEach((line, index) => { line.textContent = copy[index]; });
        } else {
            const queue = [];
            let at = 0;

            lines.forEach((line, lineIndex) => {
                const ghost = document.createElement('span');
                ghost.className = 'type-ghost';
                ghost.textContent = copy[lineIndex];

                const typed = document.createElement('span');
                typed.className = 'type-chars';

                const fragment = document.createDocumentFragment();
                [...copy[lineIndex]].forEach(char => {
                    const node = document.createElement('span');
                    node.className = char === ' ' ? 'ch gap' : 'ch';
                    node.textContent = char;
                    fragment.appendChild(node);
                    queue.push({ node, at });
                    at += 44;
                });

                at += 220;
                typed.appendChild(fragment);
                line.replaceChildren(ghost, typed);
            });

            const start = performance.now() + 140;

            const frame = now => {
                while (queue.length && now - start >= queue[0].at) {
                    queue.shift().node.classList.add('on');
                }
                if (queue.length) requestAnimationFrame(frame);
            };

            requestAnimationFrame(frame);
        }
    }

    const targets = document.querySelectorAll('[data-reveal]');
    if (targets.length) {
        if ('IntersectionObserver' in window) {
            const observer = new IntersectionObserver(entries => {
                entries.forEach(entry => {
                    if (!entry.isIntersecting) return;
                    entry.target.classList.add('in');
                    observer.unobserve(entry.target);
                });
            }, { threshold: .08, rootMargin: '0px 0px -48px 0px' });
            targets.forEach(target => observer.observe(target));
        } else {
            targets.forEach(target => target.classList.add('in'));
        }
    }

    const lightbox = document.getElementById('lightbox');
    if (!lightbox) return;

    const preview = lightbox.querySelector('img');
    const count = document.getElementById('lightboxCount');
    const caption = document.getElementById('lightboxCaption');
    const shots = [...document.querySelectorAll('[data-zoom]')];
    let current = 0;

    function show(index) {
        if (!shots.length) return;
        current = (index + shots.length) % shots.length;
        const img = shots[current];
        preview.src = img.currentSrc || img.src;
        preview.alt = img.alt;
        if (count) count.textContent = (current + 1) + ' / ' + shots.length;
        if (caption) {
            const figure = img.closest('figure');
            const text = figure ? figure.querySelector('figcaption') : null;
            caption.textContent = text ? text.textContent : (img.alt || '');
        }
    }

    shots.forEach((img, index) => {
        img.tabIndex = 0;
        img.setAttribute('role', 'button');
        img.setAttribute('aria-label', label.shot + img.alt);

        const open = () => {
            show(index);
            if (!lightbox.open) {
                lightbox.showModal();
                document.body.classList.add('modal-open');
            }
        };

        img.addEventListener('click', open);
        img.addEventListener('keydown', event => {
            if (event.key !== 'Enter' && event.key !== ' ') return;
            event.preventDefault();
            open();
        });
    });

    lightbox.querySelector('.lightbox-close').addEventListener('click', () => lightbox.close());

    lightbox.querySelectorAll('[data-lightbox]').forEach(button => {
        button.addEventListener('click', () => {
            show(current + (button.dataset.lightbox === 'next' ? 1 : -1));
        });
    });

    lightbox.addEventListener('click', event => {
        if (event.target === lightbox) lightbox.close();
    });

    window.addEventListener('keydown', event => {
        if (!lightbox.open) return;
        if (event.key === 'ArrowLeft') {
            event.preventDefault();
            show(current - 1);
        }
        if (event.key === 'ArrowRight') {
            event.preventDefault();
            show(current + 1);
        }
    });

    lightbox.addEventListener('close', () => {
        preview.removeAttribute('src');
        preview.alt = '';
        document.body.classList.remove('modal-open');
    });
})();
