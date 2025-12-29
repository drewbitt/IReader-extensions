#!/usr/bin/env python3
"""
Test script for NovelUpdates source.

This script helps validate the URL structure and selectors used in the NovelUpdates extension.
It can be run locally with a browser or with FlareSolverr to bypass Cloudflare protection.

Usage:
    python3 scripts/test_novelupdates.py [--flaresolverr URL]

Requirements:
    pip install requests beautifulsoup4

For FlareSolverr:
    docker run -d --name flaresolverr -p 8191:8191 ghcr.io/flaresolverr/flaresolverr:latest
    python3 scripts/test_novelupdates.py --flaresolverr http://localhost:8191/v1
"""

import argparse
import json
import sys
try:
    import requests
    from bs4 import BeautifulSoup
except ImportError:
    print("Missing dependencies. Install with:")
    print("  pip install requests beautifulsoup4")
    sys.exit(1)


BASE_URL = "https://www.novelupdates.com"

# Test URLs based on NovelUpdates.kt
TEST_URLS = {
    "Trending (Weekly)": "/series-ranking/?rank=week&pg=1",
    "Latest": "/novelslisting/?sort=7&order=1&status=1&pg=1",
    "Popular (All-time)": "/series-ranking/?rank=popular&pg=1",
    "Monthly": "/series-ranking/?rank=month&pg=1",
    "Search (solo leveling)": "/series-finder/?sf=1&sh=solo+leveling&sort=srank&order=asc&pg=1",
    "Search (martial)": "/series-finder/?sf=1&sh=martial&sort=srank&order=asc&pg=1",
}

# Selectors from NovelUpdates.kt
SELECTORS = {
    "list_item": "div.search_main_box_nu",
    "title": ".search_title > a",
    "link": ".search_title > a",
    "cover": "img",
    "next_page": ".digg_pagination a.next_page",
}

DETAIL_SELECTORS = {
    "title": ".seriestitlenu",
    "cover": ".seriesimg > img",
    "author": "#showauthors #authtag",
    "genres": "#seriesgenre a",
    "description": "#editdescription p",
    "status": "#editstatus",
}


def fetch_with_flaresolverr(url: str, flaresolverr_url: str) -> str:
    """Fetch URL using FlareSolverr to bypass Cloudflare."""
    payload = {
        "cmd": "request.get",
        "url": url,
        "maxTimeout": 60000
    }
    response = requests.post(flaresolverr_url, json=payload)
    data = response.json()
    if data.get("status") == "ok":
        return data["solution"]["response"]
    else:
        raise Exception(f"FlareSolverr error: {data.get('message', 'Unknown error')}")


def fetch_direct(url: str) -> str:
    """Direct fetch (will likely fail due to Cloudflare)."""
    headers = {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.5",
    }
    response = requests.get(url, headers=headers, timeout=30)
    return response.text


def test_url(name: str, path: str, fetch_func) -> dict:
    """Test a single URL and extract data using selectors."""
    url = BASE_URL + path
    print(f"\n{'='*60}")
    print(f"Testing: {name}")
    print(f"URL: {url}")
    print(f"{'='*60}")
    
    result = {
        "name": name,
        "url": url,
        "success": False,
        "novels": [],
        "has_next_page": False,
        "error": None
    }
    
    try:
        html = fetch_func(url)
        
        # Check for Cloudflare challenge
        if "Just a moment..." in html or "Enable JavaScript" in html:
            result["error"] = "Cloudflare challenge detected. Use --flaresolverr option."
            print(f"  ❌ {result['error']}")
            return result
        
        soup = BeautifulSoup(html, 'html.parser')
        
        # Find all novels
        items = soup.select(SELECTORS["list_item"])
        print(f"  Found {len(items)} items with selector '{SELECTORS['list_item']}'")
        
        for item in items[:5]:  # Only show first 5
            title_elem = item.select_one(SELECTORS["title"])
            link_elem = item.select_one(SELECTORS["link"])
            cover_elem = item.select_one(SELECTORS["cover"])
            
            novel = {
                "title": title_elem.get_text(strip=True) if title_elem else "N/A",
                "link": link_elem.get("href") if link_elem else "N/A",
                "cover": cover_elem.get("src") if cover_elem else "N/A",
            }
            result["novels"].append(novel)
            print(f"  📖 {novel['title'][:50]}...")
        
        # Check for next page
        next_page = soup.select_one(SELECTORS["next_page"])
        result["has_next_page"] = next_page is not None
        print(f"  Has next page: {result['has_next_page']}")
        
        result["success"] = len(items) > 0
        if result["success"]:
            print(f"  ✅ SUCCESS")
        else:
            print(f"  ⚠️ No results found")
            
    except Exception as e:
        result["error"] = str(e)
        print(f"  ❌ Error: {e}")
    
    return result


def main():
    parser = argparse.ArgumentParser(description="Test NovelUpdates source implementation")
    parser.add_argument("--flaresolverr", help="FlareSolverr URL (e.g., http://localhost:8191/v1)")
    parser.add_argument("--url", help="Test specific URL path (e.g., /series-finder/?sf=1&sh=test&pg=1)")
    args = parser.parse_args()
    
    if args.flaresolverr:
        print(f"Using FlareSolverr at: {args.flaresolverr}")
        fetch_func = lambda url: fetch_with_flaresolverr(url, args.flaresolverr)
    else:
        print("Using direct fetch (may fail due to Cloudflare)")
        print("For reliable testing, use: --flaresolverr http://localhost:8191/v1")
        print("Start FlareSolverr with: docker run -d -p 8191:8191 ghcr.io/flaresolverr/flaresolverr:latest")
        fetch_func = fetch_direct
    
    results = []
    
    if args.url:
        # Test specific URL
        results.append(test_url("Custom URL", args.url, fetch_func))
    else:
        # Test all URLs
        for name, path in TEST_URLS.items():
            results.append(test_url(name, path, fetch_func))
    
    # Summary
    print("\n" + "="*60)
    print("SUMMARY")
    print("="*60)
    
    success_count = sum(1 for r in results if r["success"])
    print(f"Passed: {success_count}/{len(results)}")
    
    for r in results:
        status = "✅" if r["success"] else "❌"
        print(f"  {status} {r['name']}: {len(r['novels'])} novels found")
        if r["error"]:
            print(f"      Error: {r['error']}")
    
    # Print local testing instructions
    print("\n" + "="*60)
    print("LOCAL TESTING INSTRUCTIONS")
    print("="*60)
    print("""
To test locally with Android Studio:

1. Open the project in Android Studio
2. Build the NovelUpdates extension:
   ./gradlew :extensions:individual:en:novelupdates:assembleEnRelease

3. Install on device/emulator:
   adb install -r extensions/individual/en/novelupdates/build/outputs/apk/en/release/*.apk

4. Or run the test APK:
   ./gradlew :extensions:individual:en:novelupdates:testEnDebugUnitTest

Alternative with FlareSolverr:
   docker run -d -p 8191:8191 ghcr.io/flaresolverr/flaresolverr:latest
   python3 scripts/test_novelupdates.py --flaresolverr http://localhost:8191/v1
""")


if __name__ == "__main__":
    main()
